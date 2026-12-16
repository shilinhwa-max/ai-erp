package com.aierp.module.event.job;

import com.aierp.module.event.service.EventSubscriptionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 事件投递重试扫描（V31）：每 60 秒拾取到期（next_retry_at &lt;= now）的
 * 待投递/待重试记录尝试投递；投递成功置 1，超过 max_attempts 由 Service 置死信。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "aierp.event.retry-job.enabled", havingValue = "true", matchIfMissing = true)
public class EventDeliveryRetryJob {

    private final EventSubscriptionService subscriptionService;

    @Scheduled(fixedDelayString = "${aierp.event.retry-interval-ms:60000}", initialDelay = 20000)
    public void scan() {
        try {
            int attempted = subscriptionService.attemptDue(100);
            if (attempted > 0) {
                log.info("Event delivery retry scan: attempted={}", attempted);
            }
        } catch (Exception e) {
            log.warn("Event delivery retry scan failed", e);
        }
    }
}
