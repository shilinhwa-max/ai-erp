package com.aierp.module.system.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.system.dto.LoginReq;
import com.aierp.module.system.dto.LoginResp;
import com.aierp.module.system.entity.SysRole;
import com.aierp.module.system.entity.SysRolePerm;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.entity.SysUserRole;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysRolePermMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AuthService {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysRolePermMapper rolePermMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuditService auditService;
    private final TokenBlacklistService tokenBlacklistService;

    public AuthService(SysUserMapper userMapper, SysUserRoleMapper userRoleMapper,
                       SysRoleMapper roleMapper, SysRolePermMapper rolePermMapper,
                       PasswordEncoder passwordEncoder, JwtUtil jwtUtil, AuditService auditService,
                       TokenBlacklistService tokenBlacklistService) {
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rolePermMapper = rolePermMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.auditService = auditService;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @Transactional
    public LoginResp login(LoginReq req) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.getUsername()));
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BizException(401, "用户名或密码错误");
        }
        LoginResp resp = buildTokens(user);
        user.setLastLoginTime(LocalDateTime.now());
        userMapper.updateById(user);
        auditService.record("system", "login", "sys_user", user.getId(), Map.of("username", user.getUsername()));
        return resp;
    }

    @Transactional
    public LoginResp refresh(String refreshToken) {
        Claims claims;
        try {
            claims = jwtUtil.parse(refreshToken);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BizException(401, "登录已过期，请重新登录");
        }
        if (!"refresh".equals(claims.get("type", String.class))) {
            throw new BizException(401, "无效的刷新令牌");
        }
        String jti = jwtUtil.getJti(claims);
        java.util.Date expiration = jwtUtil.getExpiration(claims);
        if (jti == null || expiration == null || !tokenBlacklistService.consume(jti,
                TokenBlacklistService.toDatabaseLocalDateTime(expiration))) {
            throw new BizException(401, "刷新令牌已使用，请重新登录");
        }
        Long userId = Long.valueOf(claims.getSubject());
        SysUser user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(401, "用户不存在或已停用");
        }
        return buildTokens(user);
    }

    /** 按用户 ID 签发令牌（供小程序登录复用） */
    public LoginResp issueTokens(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(401, "用户不存在或已停用");
        }
        return buildTokens(user);
    }

    public Long verifyPassword(String username, String password) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (user == null || user.getStatus() == null || user.getStatus() != 1
                || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BizException(401, "用户名或密码错误");
        }
        return user.getId();
    }

    private LoginResp buildTokens(SysUser user) {
        List<Long> roleIds = roleIdsOf(user.getId());
        List<SysRole> roles = roleIds.isEmpty() ? Collections.emptyList()
                : roleMapper.selectBatchIds(roleIds).stream()
                        .filter(r -> r.getStatus() != null && r.getStatus() == 1)
                        .toList();
        List<String> roleCodes = roles.stream().map(SysRole::getRoleCode).toList();
        List<String> permCodes = permCodesOf(roleIds);
        if (roleCodes.contains("ADMIN") && !permCodes.contains("*")) {
            permCodes = new ArrayList<>(permCodes);
            permCodes.add("*");
        }
        int dataScope = roles.stream().mapToInt(r -> r.getDataScope() == null ? 3 : r.getDataScope())
                .min().orElse(3);
        boolean mustChange = user.getMustChangePassword() != null && user.getMustChangePassword() == 1;
        String accessToken = jwtUtil.createToken(user.getId(), user.getUsername(), roleCodes, permCodes, mustChange);
        String refreshToken = jwtUtil.createRefreshToken(user.getId());
        LoginResp.UserBrief brief = new LoginResp.UserBrief(
                user.getId(), user.getUsername(), user.getRealName(), roleCodes, dataScope);
        return new LoginResp(accessToken, refreshToken, brief, mustChange);
    }

    /**
     * A05：首次登录强制改密（或用户主动改密）。
     * 校验旧密码 → 写入新密码 → 清除强制标记 → 重新签发令牌。
     */
    @Transactional
    public LoginResp changePassword(Long userId, String oldPassword, String newPassword) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        if (!passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new BizException(400, "原密码不正确");
        }
        validatePasswordStrength(newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new BizException(400, "新密码不能与原密码相同");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(0);
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        auditService.record("system", "change_password", "sys_user", userId,
                Map.of("username", user.getUsername()));
        return buildTokens(user);
    }

    private void validatePasswordStrength(String pwd) {
        if (pwd == null || pwd.length() < 10) {
            throw new BizException(400, "新密码长度至少 10 位");
        }
        if (pwd.length() > 64) {
            throw new BizException(400, "新密码长度不能超过 64 位");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : pwd.toCharArray()) {
            if (Character.isLetter(c)) hasLetter = true;
            if (Character.isDigit(c)) hasDigit = true;
        }
        if (!hasLetter || !hasDigit) {
            throw new BizException(400, "新密码必须同时包含字母和数字");
        }
    }

    public List<Long> roleIdsOf(Long userId) {
        return userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, userId)).stream()
                .map(SysUserRole::getRoleId).toList();
    }

    public List<String> permCodesOf(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return new ArrayList<>();
        }
        return rolePermMapper.selectList(new LambdaQueryWrapper<SysRolePerm>()
                        .in(SysRolePerm::getRoleId, roleIds)).stream()
                .map(SysRolePerm::getPermCode).distinct().collect(Collectors.toList());
    }

    public Map<Long, List<String>> roleCodesByUserIds(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        List<SysUserRole> links = userRoleMapper.selectList(new LambdaQueryWrapper<SysUserRole>()
                .in(SysUserRole::getUserId, userIds));
        if (links.isEmpty()) {
            return Map.of();
        }
        List<Long> rids = links.stream().map(SysUserRole::getRoleId).distinct().toList();
        Map<Long, String> codeById = roleMapper.selectBatchIds(rids).stream()
                .collect(Collectors.toMap(SysRole::getId, SysRole::getRoleCode, (a, b) -> a));
        return links.stream().collect(Collectors.groupingBy(SysUserRole::getUserId,
                Collectors.mapping(l -> codeById.getOrDefault(l.getRoleId(), String.valueOf(l.getRoleId())),
                        Collectors.toList())));
    }
}
