package com.aierp.module.system.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TokenBlacklistServiceTest {

    @Test
    void convertsJwtInstantUsingDatabaseZoneInsteadOfJvmDefaultZone() {
        Date expiration = Date.from(Instant.parse("2026-12-16T12:34:56Z"));

        assertEquals(LocalDateTime.of(2026, 12, 16, 20, 34, 56),
                TokenBlacklistService.toDatabaseLocalDateTime(expiration));
        assertNull(TokenBlacklistService.toDatabaseLocalDateTime(null));
    }
}
