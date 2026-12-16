package com.aierp.module.system.controller;

import com.aierp.common.ratelimit.LoginRateLimiter;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.system.dto.ChangePwdReq;
import com.aierp.module.system.dto.LoginReq;
import com.aierp.module.system.dto.LoginResp;
import com.aierp.module.system.dto.RefreshReq;
import com.aierp.module.system.service.AuthService;
import com.aierp.module.system.service.TokenBlacklistService;
import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "认证")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final LoginRateLimiter loginRateLimiter;
    private final JwtUtil jwtUtil;
    private final TokenBlacklistService tokenBlacklistService;

    public AuthController(AuthService authService, LoginRateLimiter loginRateLimiter,
                          JwtUtil jwtUtil, TokenBlacklistService tokenBlacklistService) {
        this.authService = authService;
        this.loginRateLimiter = loginRateLimiter;
        this.jwtUtil = jwtUtil;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    /** D03：登录限流——同 IP+用户名 5 分钟内失败 10 次后暂时拒绝（429）。 */
    @PostMapping("/login")
    public ApiResponse<LoginResp> login(@Valid @RequestBody LoginReq req, HttpServletRequest request) {
        String key = clientIp(request) + "|" + req.getUsername();
        loginRateLimiter.check(key);
        try {
            ApiResponse<LoginResp> resp = ApiResponse.ok(authService.login(req));
            loginRateLimiter.reset(key);
            return resp;
        } catch (com.aierp.common.exception.BizException e) {
            loginRateLimiter.fail(key);
            throw e;
        }
    }

    private String clientIp(HttpServletRequest request) {
        // Trust the socket peer. X-Forwarded-For is attacker-controlled unless a trusted
        // proxy strips and rewrites it; deployments can resolve proxy headers at the edge.
        return request.getRemoteAddr();
    }

    @PostMapping("/refresh")
    public ApiResponse<LoginResp> refresh(@Valid @RequestBody RefreshReq req) {
        return ApiResponse.ok(authService.refresh(req.getRefreshToken()));
    }

    /**
     * A05：首次登录强制改密 / 用户主动改密。
     * 成功后清除 mustChangePassword 并重新签发令牌。
     */
    @PostMapping("/change-password")
    public ApiResponse<LoginResp> changePassword(@Valid @RequestBody ChangePwdReq req) {
        return ApiResponse.ok(authService.changePassword(
                CurrentUser.id(), req.getOldPassword(), req.getNewPassword()));
    }

    /**
     * Token 吊销：登出时将当前 access token 加入黑名单。
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String token = header.substring(7);
                Claims claims = jwtUtil.parse(token);
                String jti = jwtUtil.getJti(claims);
                java.util.Date exp = jwtUtil.getExpiration(claims);
                if (jti != null && exp != null) {
                    tokenBlacklistService.blacklist(jti,
                            TokenBlacklistService.toDatabaseLocalDateTime(exp));
                }
            } catch (Exception ignored) {
                // 解析失败也允许登出（可能 token 已过期）
            }
        }
        return ApiResponse.ok();
    }
}
