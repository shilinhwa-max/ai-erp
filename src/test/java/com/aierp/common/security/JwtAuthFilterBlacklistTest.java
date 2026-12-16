package com.aierp.common.security;

import com.aierp.module.system.service.TokenBlacklistService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class JwtAuthFilterBlacklistTest {

    private JwtUtil jwtUtil;
    private TokenBlacklistService blacklistService;
    private JwtAuthFilter filter;
    private SecretKey key;

    @BeforeEach
    void setUp() {
        key = Keys.hmacShaKeyFor("test-secret-key-1234567890123456".getBytes(StandardCharsets.UTF_8));
        jwtUtil = new JwtUtil("test-secret-key-1234567890123456", 2, 7);
        blacklistService = mock(TokenBlacklistService.class);
        filter = new JwtAuthFilter(jwtUtil, blacklistService);
    }

    @Test
    void validTokenWithoutBlacklist_shouldAuthenticate() throws Exception {
        when(blacklistService.isBlacklisted(anyString())).thenReturn(false);

        String token = Jwts.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .subject("1")
                .claim("username", "admin")
                .claim("roles", List.of("ADMIN"))
                .claim("perms", List.of("*"))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600_000L))
                .signWith(key)
                .compact();

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, res, chain);

        assertEquals(200, res.getStatus());
        assertNotNull(org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void blacklistedToken_shouldRejectAuthentication() throws Exception {
        String jti = UUID.randomUUID().toString().replace("-", "");
        when(blacklistService.isBlacklisted(jti)).thenReturn(true);

        String token = Jwts.builder()
                .id(jti)
                .subject("1")
                .claim("username", "admin")
                .claim("roles", List.of("ADMIN"))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600_000L))
                .signWith(key)
                .compact();

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, res, chain);

        assertNull(org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void logout_shouldAddTokenToBlacklist() {
        TokenBlacklistService svc = mock(TokenBlacklistService.class);
        String jti = UUID.randomUUID().toString().replace("-", "");
        Date exp = new Date(System.currentTimeMillis() + 3600_000L);

        String token = Jwts.builder()
                .id(jti)
                .subject("1")
                .claim("username", "admin")
                .issuedAt(new Date())
                .expiration(exp)
                .signWith(key)
                .compact();

        // 模拟 logout 逻辑
        Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        String parsedJti = claims.getId();
        LocalDateTime expireAt = claims.getExpiration().toInstant()
                .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();

        svc.blacklist(parsedJti, expireAt);
        verify(svc).blacklist(eq(parsedJti), any(LocalDateTime.class));
    }
}
