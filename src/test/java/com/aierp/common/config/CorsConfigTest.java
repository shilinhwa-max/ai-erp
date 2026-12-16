package com.aierp.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R-14：CORS 白名单行为固化。
 *
 * 默认（未配置）不放开任何来源；配置白名单后仅对 /api/** 生效且允许携带凭据；
 * 显式配置 * 视为配置错误，启动即失败。
 */
class CorsConfigTest {

    @Test
    void blankConfigRegistersNothing() {
        CorsConfigurationSource source = new CorsConfig("").corsConfigurationSource();
        assertNull(source.getCorsConfiguration(request("/api/base/material")));
    }

    @Test
    void whitelistedOriginGetsCredentialedCorsOnApiOnly() {
        CorsConfigurationSource source = new CorsConfig("https://erp.example.com, https://bi.example.com")
                .corsConfigurationSource();

        CorsConfiguration api = source.getCorsConfiguration(request("/api/base/material"));
        assertNotNull(api);
        assertEquals(2, api.getAllowedOrigins().size());
        assertTrue(api.getAllowedOrigins().contains("https://erp.example.com"));
        assertTrue(api.getAllowedOrigins().contains("https://bi.example.com"));
        assertEquals(Boolean.TRUE, api.getAllowCredentials());
        assertTrue(api.getAllowedMethods().contains("POST"));
        assertTrue(api.getAllowedHeaders().contains("X-Idempotency-Key"));
        assertTrue(api.getExposedHeaders().contains("X-Trace-Id"));

        // 非 /api 路径不注册跨域
        assertNull(source.getCorsConfiguration(request("/console.html")));
    }

    @Test
    void wildcardOriginRejected() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new CorsConfig("https://erp.example.com,*"));
        assertTrue(e.getMessage().contains("*"));
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
        req.setRequestURI(uri);
        return req;
    }
}
