package com.aierp.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Component
public class JwtUtil {

    private final SecretKey key;
    private final long expireMs;
    private final long refreshMs;

    public JwtUtil(@Value("${aierp.jwt.secret}") String secret,
                   @Value("${aierp.jwt.expire-hours}") long expireHours,
                   @Value("${aierp.jwt.refresh-days}") long refreshDays) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expireMs = expireHours * 3600_000L;
        this.refreshMs = refreshDays * 86400_000L;
    }

    public String createToken(Long userId, String username, List<String> roles, List<String> perms) {
        return createToken(userId, username, roles, perms, false);
    }

    public String createToken(Long userId, String username, List<String> roles, List<String> perms,
                              boolean mustChangePassword) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .subject(String.valueOf(userId))
                .claim("username", username)
                .claim("roles", roles)
                .claim("perms", perms)
                .claim("mustChangePassword", mustChangePassword)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireMs))
                .signWith(key)
                .compact();
    }

    public String createRefreshToken(Long userId) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .subject(String.valueOf(userId))
                .claim("type", "refresh")
                .issuedAt(now)
                .expiration(new Date(now.getTime() + refreshMs))
                .signWith(key)
                .compact();
    }

    /** 小程序绑定令牌：5 分钟有效，subject=openid，type=bind */
    public String createBindToken(String openid) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .subject(openid)
                .claim("type", "bind")
                .issuedAt(now)
                .expiration(new Date(now.getTime() + 5 * 60_000L))
                .signWith(key)
                .compact();
    }

    /**
     * 解析并校验 token，失败抛出 jjwt 异常
     */
    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public String getJti(Claims claims) {
        return claims.getId();
    }

    public Date getExpiration(Claims claims) {
        return claims.getExpiration();
    }
}
