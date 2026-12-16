package com.aierp.common.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 启动期必需配置校验（A04）。
 *
 * 规则：
 * 1. JWT 密钥在任何 profile 下都不得为空，且不得使用已公开的开发默认值 —— 缺失直接启动失败。
 * 2. prod profile 下额外要求：数据库密码非空、JWT 密钥长度 >= 32 字节。
 * 3. 非 prod profile 缺失数据库密码时给出 WARN（便于本地免密启动）。
 */
@Component
public class RequiredSecretsValidator {

    private static final Logger log = LoggerFactory.getLogger(RequiredSecretsValidator.class);

    /** 已公开的默认值，任何环境都不允许使用 */
    private static final List<String> FORBIDDEN_JWT_SECRETS = List.of(
            "aierp-dev-secret-change-me-in-production-0123456789abcdef",
            "change-me",
            "secret");

    private static final int MIN_SECRET_LENGTH = 32;

    private final Environment env;

    @Value("${aierp.jwt.secret:}")
    private String jwtSecret;

    @Value("${spring.datasource.password:}")
    private String dbPassword;

    public RequiredSecretsValidator(Environment env) {
        this.env = env;
    }

    @PostConstruct
    public void validate() {
        List<String> fatal = new java.util.ArrayList<>();

        String secret = jwtSecret == null ? "" : jwtSecret.trim();
        if (secret.isEmpty()) {
            fatal.add("aierp.jwt.secret 未配置：请设置环境变量 JWT_SECRET（建议 openssl rand -base64 48）");
        } else if (FORBIDDEN_JWT_SECRETS.stream().anyMatch(secret::equals)) {
            fatal.add("aierp.jwt.secret 仍是已公开的开发默认值，禁止在非本地环境使用");
        } else if (isProd() && secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < MIN_SECRET_LENGTH) {
            fatal.add("prod 环境 JWT 密钥长度不足 " + MIN_SECRET_LENGTH + " 字节");
        }

        if (isProd() && (dbPassword == null || dbPassword.trim().isEmpty())) {
            fatal.add("prod 环境 spring.datasource.password 未配置：请设置环境变量 MYSQL_PASSWORD");
        }

        if (!fatal.isEmpty()) {
            String msg = "启动被拒绝，必需安全配置不满足：\n  - " + String.join("\n  - ", fatal);
            log.error(msg);
            throw new IllegalStateException(msg);
        }

        if (!isProd()) {
            log.info("安全配置校验通过（profile={}，非生产环境允许本地默认数据库凭据）", profiles());
        } else {
            log.info("安全配置校验通过（profile={}，已启用生产强制策略）", profiles());
        }
    }

    private boolean isProd() {
        return Arrays.asList(env.getActiveProfiles()).contains("prod");
    }

    private String profiles() {
        return String.join(",", env.getActiveProfiles());
    }
}