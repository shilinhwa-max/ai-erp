package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.system.dto.LoginResp;
import com.aierp.module.system.dto.WxBindReq;
import com.aierp.module.system.dto.WxLoginResp;
import com.aierp.module.system.entity.SysBindRequest;
import com.aierp.module.system.mapper.SysBindRequestMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/**
 * 小程序登录/绑定：
 * wx code → openid（code2session，未配置 appid 时走 mock）→ sys_bind_request 状态机
 * 无记录/已拒绝 → NEED_BIND（发 5 分钟 bindToken）→ wx/bind 提交账密 → 待审(status=0)
 * 待审 → PENDING；审批通过(status=1) → 签发 JWT（BOUND）。
 */
@Service
public class WxService {

    private static final Logger log = LoggerFactory.getLogger(WxService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final SysBindRequestMapper bindRequestMapper;
    private final AuthService authService;
    private final JwtUtil jwtUtil;
    private final AuditService auditService;
    private final String appId;
    private final String appSecret;

    public WxService(SysBindRequestMapper bindRequestMapper, AuthService authService,
                     JwtUtil jwtUtil, AuditService auditService,
                     @Value("${aierp.wechat.app-id:}") String appId,
                     @Value("${aierp.wechat.app-secret:}") String appSecret) {
        this.bindRequestMapper = bindRequestMapper;
        this.authService = authService;
        this.jwtUtil = jwtUtil;
        this.auditService = auditService;
        this.appId = appId;
        this.appSecret = appSecret;
    }

    // ============ 登录 ============

    public WxLoginResp login(String code) {
        if (code == null || code.isBlank()) {
            throw new BizException(400, "code 不能为空");
        }
        String openid = code2session(code);
        SysBindRequest rec = bindRequestMapper.selectOne(new LambdaQueryWrapper<SysBindRequest>()
                .eq(SysBindRequest::getOpenid, openid));
        if (rec == null || rec.getStatus() == null || rec.getStatus() == 2) {
            return WxLoginResp.needBind(jwtUtil.createBindToken(openid));
        }
        if (rec.getStatus() == 0) {
            return WxLoginResp.pending("绑定申请待管理员审批");
        }
        // status == 1：已通过
        LoginResp tokens = authService.issueTokens(rec.getUserId());
        auditService.record("system", "wx_login", "sys_bind_request", rec.getId(),
                java.util.Map.of("openid", openid, "userId", rec.getUserId()));
        return WxLoginResp.bound(tokens);
    }

    // ============ 绑定申请 ============

    @Transactional
    public void bind(String bindToken, WxBindReq req) {
        String openid = parseBindToken(bindToken);
        Long userId = authService.verifyPassword(req.getUsername(), req.getPassword());
        SysBindRequest rec = bindRequestMapper.selectOne(new LambdaQueryWrapper<SysBindRequest>()
                .eq(SysBindRequest::getOpenid, openid));
        if (rec == null) {
            rec = new SysBindRequest();
            rec.setOpenid(openid);
            rec.setUserId(userId);
            rec.setStatus(0);
            rec.setBindMode(1);
            rec.setNickname(req.getNickname());
            rec.setAvatarUrl(req.getAvatarUrl());
            bindRequestMapper.insert(rec);
        } else if (rec.getStatus() == 0) {
            throw new BizException(409, "绑定申请正在审批中，请勿重复提交");
        } else if (rec.getStatus() == 1) {
            throw new BizException(409, "该微信已绑定用户");
        } else {
            // 被拒绝 → 重新提交
            rec.setUserId(userId);
            rec.setStatus(0);
            rec.setNickname(req.getNickname());
            rec.setAvatarUrl(req.getAvatarUrl());
            rec.setApproveBy(null);
            bindRequestMapper.updateById(rec);
        }
        auditService.record("system", "wx_bind", "sys_bind_request", rec.getId(),
                java.util.Map.of("openid", openid, "username", req.getUsername()));
    }

    private String parseBindToken(String token) {
        Claims claims;
        try {
            claims = jwtUtil.parse(token);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BizException(401, "绑定令牌无效或已过期，请重新发起登录");
        }
        if (!"bind".equals(claims.get("type", String.class))) {
            throw new BizException(401, "无效的绑定令牌");
        }
        return claims.getSubject();
    }

    // ============ 审批（PC 管理员） ============

    public List<SysBindRequest> listRequests(Integer status) {
        return bindRequestMapper.selectList(new LambdaQueryWrapper<SysBindRequest>()
                .eq(status != null, SysBindRequest::getStatus, status)
                .orderByDesc(SysBindRequest::getId));
    }

    @Transactional
    public void approve(Long id, boolean pass, Long adminId) {
        SysBindRequest rec = bindRequestMapper.selectById(id);
        if (rec == null) {
            throw new BizException(404, "绑定申请不存在");
        }
        if (rec.getStatus() == null || rec.getStatus() != 0) {
            throw new BizException(409, "该申请不是待审批状态（当前 " + rec.getStatus() + "）");
        }
        rec.setStatus(pass ? 1 : 2);
        rec.setApproveBy(adminId);
        bindRequestMapper.updateById(rec);
        auditService.record("system", pass ? "wx_bind_approve" : "wx_bind_reject",
                "sys_bind_request", id, java.util.Map.of("openid", rec.getOpenid()));
    }

    // ============ code2session ============

    /**
     * 微信登录凭证校验。未配置 appid（开发环境）时 mock：openid = "mock_" + code。
     */
    private String code2session(String code) {
        if (appId == null || appId.isBlank()) {
            return "mock_" + code;
        }
        String url = "https://api.weixin.qq.com/sns/jscode2session"
                + "?appid=" + URLEncoder.encode(appId, StandardCharsets.UTF_8)
                + "&secret=" + URLEncoder.encode(appSecret, StandardCharsets.UTF_8)
                + "&js_code=" + URLEncoder.encode(code, StandardCharsets.UTF_8)
                + "&grant_type=authorization_code";
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5)).build();
            HttpResponse<String> resp = client.send(
                    HttpRequest.newBuilder(URI.create(url)).GET().timeout(Duration.ofSeconds(8)).build(),
                    HttpResponse.BodyHandlers.ofString());
            JsonNode node = MAPPER.readTree(resp.body());
            if (node.path("errcode").asInt(0) != 0) {
                throw new BizException(401, "微信登录失败: " + node.path("errmsg").asText());
            }
            String openid = node.path("openid").asText("");
            if (openid.isEmpty()) {
                throw new BizException(401, "微信登录失败: 未返回 openid");
            }
            return openid;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("code2session 调用失败", e);
            throw new BizException(500, "微信登录服务不可用");
        }
    }
}
