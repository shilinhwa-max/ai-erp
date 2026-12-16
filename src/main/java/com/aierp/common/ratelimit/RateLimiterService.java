package com.aierp.common.ratelimit;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * D03：进程内固定窗口限流（无 Redis 依赖，单实例部署场景足够）。
 * 超限返回 false，由调用方决定 429/BizException。
 */
@Component
public class RateLimiterService {

    private static final int MAX_KEYS = 10000;

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    private static final class Window {
        final long start;
        final int count;
        Window(long start, int count) {
            this.start = start;
            this.count = count;
        }
    }

    /** 尝试获取一次配额：窗口内第 limit 次（含）以内放行，超限拒绝。 */
    public boolean tryAcquire(String key, int limit, Duration window) {
        if (windows.size() > MAX_KEYS) {
            windows.clear();
        }
        long now = System.currentTimeMillis();
        long winMs = window.toMillis();
        boolean[] allowed = {false};
        windows.compute(key, (k, cur) -> {
            if (cur == null || now - cur.start >= winMs) {
                allowed[0] = true;
                return new Window(now, 1);
            }
            if (cur.count < limit) {
                allowed[0] = true;
                return new Window(cur.start, cur.count + 1);
            }
            allowed[0] = false;
            return cur;
        });
        return allowed[0];
    }

    public void reset(String key) {
        windows.remove(key);
    }
}
