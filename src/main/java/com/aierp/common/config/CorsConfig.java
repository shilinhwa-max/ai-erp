package com.aierp.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * R-14：CORS 白名单（分离部署时启用）。
 *
 * 默认不放开任何跨域来源（同源部署无影响）；通过 {@code aierp.cors.allowed-origins}
 * 配置逗号分隔的来源白名单（如 {@code https://erp.example.com}）。
 * 明确禁止 {@code *} 与 allowCredentials 组合，防止凭据被任意站点读取。
 */
@Configuration
public class CorsConfig {

    private final List<String> allowedOrigins;

    public CorsConfig(@Value("${aierp.cors.allowed-origins:}") String allowedOrigins) {
        this.allowedOrigins = parse(allowedOrigins);
    }

    private static List<String> parse(String raw) {
        List<String> list = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return list;
        }
        Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .filter(s -> {
                    if ("*".equals(s)) {
                        throw new IllegalStateException("aierp.cors.allowed-origins 不允许配置 *（与携带凭据冲突）");
                    }
                    return true;
                })
                .forEach(list::add);
        return list;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (allowedOrigins.isEmpty()) {
            return source;
        }
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With",
                "X-Idempotency-Key", "X-Trace-Id"));
        config.setExposedHeaders(List.of("X-Trace-Id", "Content-Disposition"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
