package com.aierp.common.ratelimit;

import com.aierp.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * D03：登录暴力破解防护——同一 IP+用户名窗口内失败达阈值后暂时拒绝（429）。
 * 成功登录清除计数；进程内实现（单实例部署）。
 */
@Component
public class LoginRateLimiter {

    static final int MAX_FAILS = 10;
    static final long WINDOW_MS = 5 * 60_000L;
    static final int MAX_TRACKED_KEYS = 10_000;
    private static final long CLEANUP_INTERVAL_MS = 30_000L;

    private final LinkedHashMap<String, FailureWindow> fails = new LinkedHashMap<>(128, 0.75f, true);
    private long nextCleanupAt;

    private static final class FailureWindow {
        private final long startedAt;
        private int count;

        private FailureWindow(long startedAt, int count) {
            this.startedAt = startedAt;
            this.count = count;
        }
    }

    /** 登录前检查：锁定中抛 429。 */
    public synchronized void check(String key) {
        long now = System.currentTimeMillis();
        purgeExpired(now);
        FailureWindow w = fails.get(key);
        if (w == null) {
            return;
        }
        if (now - w.startedAt >= WINDOW_MS) {
            fails.remove(key);
            return;
        }
        if (w.count >= MAX_FAILS) {
            throw new BizException(429, "登录失败次数过多，请 " + (WINDOW_MS / 60000) + " 分钟后再试");
        }
    }

    /** 登录失败计数。 */
    public synchronized void fail(String key) {
        long now = System.currentTimeMillis();
        purgeExpired(now);
        FailureWindow w = fails.get(key);
        if (w != null) {
            w.count++;
            return;
        }
        evictOldestIfFull();
        fails.put(key, new FailureWindow(now, 1));
    }

    /** 登录成功清除计数。 */
    public synchronized void reset(String key) {
        fails.remove(key);
    }

    private void purgeExpired(long now) {
        if (now < nextCleanupAt) return;
        nextCleanupAt = now + CLEANUP_INTERVAL_MS;
        Iterator<Map.Entry<String, FailureWindow>> iterator = fails.entrySet().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().getValue().startedAt >= WINDOW_MS) {
                iterator.remove();
            }
        }
    }

    private void evictOldestIfFull() {
        if (fails.size() < MAX_TRACKED_KEYS) return;
        Iterator<String> iterator = fails.keySet().iterator();
        if (iterator.hasNext()) {
            iterator.next();
            iterator.remove();
        }
    }
}
