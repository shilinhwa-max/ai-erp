package com.aierp.common.ratelimit;

import com.aierp.common.exception.BizException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RateLimiterServiceTest {

    @Test
    void withinLimitAllowedThenRejected() {
        RateLimiterService rl = new RateLimiterService();
        for (int i = 0; i < 5; i++) {
            assertTrue(rl.tryAcquire("k", 5, Duration.ofMinutes(1)), "第 " + (i + 1) + " 次应放行");
        }
        assertFalse(rl.tryAcquire("k", 5, Duration.ofMinutes(1)), "超限应拒绝");
        // 不同 key 互不影响
        assertTrue(rl.tryAcquire("other", 5, Duration.ofMinutes(1)));
    }

    @Test
    void resetClearsWindow() {
        RateLimiterService rl = new RateLimiterService();
        assertTrue(rl.tryAcquire("k", 1, Duration.ofMinutes(1)));
        assertFalse(rl.tryAcquire("k", 1, Duration.ofMinutes(1)));
        rl.reset("k");
        assertTrue(rl.tryAcquire("k", 1, Duration.ofMinutes(1)));
    }

    @Test
    void loginLimiterLocksAfterMaxFails() {
        LoginRateLimiter ll = new LoginRateLimiter();
        String key = "1.2.3.4|admin";
        for (int i = 0; i < LoginRateLimiter.MAX_FAILS; i++) {
            ll.fail(key);
        }
        BizException ex = assertThrows(BizException.class, () -> ll.check(key));
        assertEquals(429, ex.getCode());
        // 成功后解锁
        ll.reset(key);
        ll.check(key);
    }

    @Test
    void loginLimiterOtherKeysUnaffected() {
        LoginRateLimiter ll = new LoginRateLimiter();
        for (int i = 0; i < LoginRateLimiter.MAX_FAILS; i++) {
            ll.fail("1.2.3.4|admin");
        }
        ll.check("1.2.3.4|other-user");
        ll.check("5.6.7.8|admin");
    }

    @Test
    void loginLimiterBoundsTrackedKeysWithoutDroppingRecentlyUsedLockouts() {
        LoginRateLimiter ll = new LoginRateLimiter();
        for (int i = 0; i < LoginRateLimiter.MAX_TRACKED_KEYS; i++) {
            ll.fail("ip|user-" + i);
        }
        String protectedKey = "ip|user-0";
        for (int i = 1; i < LoginRateLimiter.MAX_FAILS; i++) {
            ll.fail(protectedKey);
        }

        ll.fail("ip|new-user");

        assertThrows(BizException.class, () -> ll.check(protectedKey));
        // The oldest unused key is evicted so arbitrary usernames cannot grow the map forever.
        ll.check("ip|user-1");
    }
}
