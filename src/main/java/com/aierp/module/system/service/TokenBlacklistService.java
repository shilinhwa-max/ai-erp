package com.aierp.module.system.service;

import com.aierp.module.system.mapper.TokenBlacklistMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

@Slf4j
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private static final ZoneId DATABASE_ZONE = ZoneId.of("Asia/Shanghai");

    private final TokenBlacklistMapper mapper;

    /** Convert JWT instants to the wall-clock zone used by MySQL DATETIME values in this app. */
    public static LocalDateTime toDatabaseLocalDateTime(Date instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant.toInstant(), DATABASE_ZONE);
    }

    public boolean isBlacklisted(String jti) {
        if (jti == null || jti.isBlank()) return false;
        return mapper.countByJti(jti) > 0;
    }

    public void blacklist(String jti, LocalDateTime expireAt) {
        if (jti == null || jti.isBlank() || expireAt == null) return;
        if (mapper.insertIfAbsent(jti, expireAt) == 1) {
            log.info("Token blacklisted: jti={}", jti);
        }
    }

    /** Atomically consumes a one-time token ID; only the first caller succeeds. */
    public boolean consume(String jti, LocalDateTime expireAt) {
        if (jti == null || jti.isBlank() || expireAt == null) return false;
        return mapper.insertIfAbsent(jti, expireAt) == 1;
    }

    /** 定时清理已过期的黑名单记录（每天凌晨 3 点） */
    @Scheduled(cron = "0 0 3 * * ?")
    public void cleanExpired() {
        // Compare against MySQL's clock so host JVM and database timezone settings cannot diverge.
        int rows = mapper.deleteExpired();
        if (rows > 0) {
            log.info("Cleaned {} expired token blacklist entries", rows);
        }
    }
}
