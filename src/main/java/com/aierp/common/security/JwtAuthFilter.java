package com.aierp.common.security;

import com.aierp.module.system.service.TokenBlacklistService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 认证过滤器：从 Authorization: Bearer 解析用户。
 * 本类不加 @Component，仅由 SecurityConfig 注册，避免被 Servlet 容器重复注册。
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    /**
     * A05：处于"必须改密"状态时，仅允许以下端点。
     * 其余业务接口一律拒绝，直到用户完成改密。
     */
    private static final List<String> MUST_CHANGE_ALLOWED = List.of(
            "/api/health",
            "/api/auth/change-password",
            "/api/auth/refresh",
            "/doc.html", "/webjars/", "/favicon.ico",
            "/swagger-ui", "/v3/api-docs", "/error");

    private final JwtUtil jwtUtil;
    private final TokenBlacklistService tokenBlacklistService;

    public JwtAuthFilter(JwtUtil jwtUtil, TokenBlacklistService tokenBlacklistService) {
        this.jwtUtil = jwtUtil;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String rawToken = header.substring(7);
                Claims claims = jwtUtil.parse(rawToken);

                // Token 吊销检查
                String jti = jwtUtil.getJti(claims);
                if (jti != null && tokenBlacklistService.isBlacklisted(jti)) {
                    SecurityContextHolder.clearContext();
                    chain.doFilter(request, response);
                    return;
                }

                String type = claims.get("type", String.class);
                if (!"refresh".equals(type) && !"bind".equals(type)) {
                    boolean mustChange = Boolean.TRUE.equals(claims.get("mustChangePassword", Boolean.class));
                    if (mustChange && !isAllowedDuringPasswordChange(request)) {
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write(
                                "{\"code\":403,\"message\":\"首次登录必须先修改密码，请调用 /api/auth/change-password\",\"data\":null}");
                        return;
                    }
                    Long userId = Long.valueOf(claims.getSubject());
                    String username = claims.get("username", String.class);
                    @SuppressWarnings("unchecked")
                    List<String> roles = claims.get("roles", List.class);
                    @SuppressWarnings("unchecked")
                    List<String> perms = claims.get("perms", List.class);
                    java.util.ArrayList<SimpleGrantedAuthority> authorities = new java.util.ArrayList<>();
                    (roles == null ? List.<String>of() : roles)
                            .forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
                    (perms == null ? List.<String>of() : perms)
                            .forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
                    AuthUser user = new AuthUser(userId, username, roles == null ? List.of() : roles);
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(user, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception ignored) {
                // token 无效/过期：不设置认证，由入口点返回 401
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    private boolean isAllowedDuringPasswordChange(HttpServletRequest request) {
        String path = request.getRequestURI();
        for (String allowed : MUST_CHANGE_ALLOWED) {
            if (path.startsWith(allowed)) {
                return true;
            }
        }
        return false;
    }
}
