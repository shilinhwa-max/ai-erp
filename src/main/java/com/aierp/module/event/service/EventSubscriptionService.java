package com.aierp.module.event.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.event.entity.BizEventEntity;
import com.aierp.module.event.entity.EventDeliveryEntity;
import com.aierp.module.event.entity.EventSubscriptionEntity;
import com.aierp.module.event.mapper.EventDeliveryMapper;
import com.aierp.module.event.mapper.EventSubscriptionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 事件订阅与投递服务（V31，P4b 收尾）。
 *
 * <p>链路：{@link com.aierp.common.doc.EventPublisher} 落 biz_event 后，
 * 在本事务内写入投递记录（status=0），事务提交后异步尝试投递；
 * 失败按指数退避排入 next_retry_at，由 {@code EventDeliveryRetryJob} 定时扫描重试，
 * 超过 max_attempts 进入死信（status=3），可手动重试。</p>
 *
 * <p>投递协议：HTTP POST JSON，头 {@code X-Event-Id}/{@code X-Event-Type}；
 * 订阅配置了 secret 时附加 {@code X-Event-Signature = HMAC-SHA256(secret, body)}（hex）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EventSubscriptionService {

    /** 重试退避（分钟），按 attempts-1 取，超出取末位 */
    private static final int[] BACKOFF_MINUTES = {1, 5, 15, 60, 360};

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final EventSubscriptionMapper subscriptionMapper;
    private final EventDeliveryMapper deliveryMapper;
    private final ObjectMapper objectMapper;

    // ---------------- 订阅 CRUD ----------------

    public List<EventSubscriptionEntity> listSubscriptions() {
        return subscriptionMapper.selectList(new LambdaQueryWrapper<EventSubscriptionEntity>()
                .orderByDesc(EventSubscriptionEntity::getId));
    }

    public EventSubscriptionEntity getSubscription(Long id) {
        return subscriptionMapper.selectById(id);
    }

    public EventSubscriptionEntity saveSubscription(EventSubscriptionEntity sub) {
        validate(sub);
        if (sub.getCode() == null || sub.getCode().isBlank()) {
            sub.setCode("SUB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }
        sub.setStatus(sub.getStatus() == null ? 1 : sub.getStatus());
        sub.setMaxAttempts(sub.getMaxAttempts() == null || sub.getMaxAttempts() < 1 ? 5 : sub.getMaxAttempts());
        sub.setSecret(sub.getSecret() == null ? "" : sub.getSecret());
        subscriptionMapper.insert(sub);
        return sub;
    }

    public EventSubscriptionEntity updateSubscription(Long id, EventSubscriptionEntity req) {
        EventSubscriptionEntity sub = subscriptionMapper.selectById(id);
        if (sub == null) {
            throw new BizException(404, "订阅不存在");
        }
        sub.setName(req.getName());
        sub.setEventTypes(req.getEventTypes());
        sub.setTargetUrl(req.getTargetUrl());
        sub.setMaxAttempts(req.getMaxAttempts() == null || req.getMaxAttempts() < 1 ? 5 : req.getMaxAttempts());
        sub.setRemark(req.getRemark());
        if (req.getStatus() != null) {
            sub.setStatus(req.getStatus());
        }
        // secret 空值语义：保持原值（避免误清空）；非空才更新
        if (req.getSecret() != null && !req.getSecret().isBlank()) {
            sub.setSecret(req.getSecret());
        }
        validate(sub);
        subscriptionMapper.updateById(sub);
        return sub;
    }

    public void deleteSubscription(Long id) {
        subscriptionMapper.deleteById(id);
    }

    private void validate(EventSubscriptionEntity sub) {
        if (sub.getName() == null || sub.getName().isBlank()) {
            throw new BizException(400, "订阅名称不能为空");
        }
        if (sub.getTargetUrl() == null
                || (!sub.getTargetUrl().startsWith("http://") && !sub.getTargetUrl().startsWith("https://"))) {
            throw new BizException(400, "目标地址必须以 http:// 或 https:// 开头");
        }
        if (sub.getEventTypes() == null || sub.getEventTypes().isBlank()) {
            sub.setEventTypes("*");
        }
    }

    // ---------------- 事件分发 ----------------

    /** 监听该 docType 的启用订阅（'*' 或列表包含）；未启用/已删除不匹配。 */
    public boolean matches(EventSubscriptionEntity sub, String docType) {
        if (sub.getStatus() == null || sub.getStatus() != 1) {
            return false;
        }
        String types = sub.getEventTypes();
        if (types == null || types.isBlank() || "*".equals(types.trim())) {
            return true;
        }
        return Arrays.stream(types.split(","))
                .map(String::trim)
                .anyMatch(t -> t.equals(docType));
    }

    /**
     * 事件发布后调用（在发布方事务内）：为每个匹配订阅写入待投递记录。
     * 若当前无事务则直接尝试投递；有事务则注册 afterCommit 回调，避免事务回滚后投递“幽灵事件”。
     */
    public void registerDeliveries(BizEventEntity event) {
        List<EventSubscriptionEntity> subs = subscriptionMapper.selectList(
                new LambdaQueryWrapper<EventSubscriptionEntity>().eq(EventSubscriptionEntity::getStatus, 1));
        int created = 0;
        for (EventSubscriptionEntity sub : subs) {
            if (!matches(sub, event.getDocType())) {
                continue;
            }
            EventDeliveryEntity d = new EventDeliveryEntity();
            d.setSubscriptionId(sub.getId());
            d.setSubscriptionName(sub.getName());
            d.setEventId(event.getId());
            d.setEventType(event.getDocType());
            d.setEventAction(event.getAction());
            d.setPayload(buildPayload(event));
            d.setStatus(EventDeliveryEntity.ST_PENDING);
            d.setAttempts(0);
            d.setMaxAttempts(sub.getMaxAttempts() == null || sub.getMaxAttempts() < 1 ? 5 : sub.getMaxAttempts());
            // 留 2s 缓冲：MySQL DATETIME 秒级四舍五入，整秒插入可能被进位到下一秒导致「未到期」
            d.setNextRetryAt(LocalDateTime.now().minusSeconds(2));
            deliveryMapper.insert(d);
            created++;
        }
        if (created == 0) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    attemptDue(50);
                }
            });
        } else {
            attemptDue(50);
        }
    }

    private String buildPayload(BizEventEntity event) {
        try {
            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("eventId", event.getId());
            body.put("module", event.getModule());
            body.put("docType", event.getDocType());
            body.put("docId", event.getDocId());
            body.put("action", event.getAction());
            body.put("summary", event.getSummary());
            body.put("payload", event.getPayload());
            body.put("occurredAt", String.valueOf(event.getOccurredAt()));
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            log.warn("事件 payload 序列化失败 event={}", event.getId(), e);
            return "{}";
        }
    }

    // ---------------- 投递与重试 ----------------

    /** 扫描到期的待投递/待重试记录并尝试投递（定时任务与 afterCommit 共用）。 */
    public int attemptDue(int limit) {
        List<EventDeliveryEntity> due = deliveryMapper.selectList(
                new LambdaQueryWrapper<EventDeliveryEntity>()
                        .in(EventDeliveryEntity::getStatus,
                                EventDeliveryEntity.ST_PENDING, EventDeliveryEntity.ST_RETRYING)
                        .le(EventDeliveryEntity::getNextRetryAt, LocalDateTime.now())
                        .orderByAsc(EventDeliveryEntity::getId)
                        .last("LIMIT " + Math.max(1, limit)));
        int attempted = 0;
        for (EventDeliveryEntity d : due) {
            deliver(d);
            attempted++;
        }
        return attempted;
    }

    /** 手动重试：重置为待投递并立即尝试。 */
    public EventDeliveryEntity manualRetry(Long deliveryId) {
        EventDeliveryEntity d = deliveryMapper.selectById(deliveryId);
        if (d == null) {
            throw new BizException(404, "投递记录不存在");
        }
        d.setStatus(EventDeliveryEntity.ST_PENDING);
        d.setNextRetryAt(LocalDateTime.now().minusSeconds(2));
        deliveryMapper.updateById(d);
        deliver(d);
        return deliveryMapper.selectById(deliveryId);
    }

    /** 执行一次投递并更新状态（不在事务内执行，逐条自动提交）。 */
    public EventDeliveryEntity deliver(EventDeliveryEntity d) {
        EventSubscriptionEntity sub = subscriptionMapper.selectById(d.getSubscriptionId());
        if (sub == null || sub.getStatus() == null || sub.getStatus() != 1) {
            markDeadOrError(d, "订阅不存在或已停用");
            return d;
        }
        int code;
        String error = null;
        try {
            code = postPayload(sub.getTargetUrl(), sub.getSecret(), d.getPayload(),
                    d.getEventId(), d.getEventType());
        } catch (Exception e) {
            code = 0;
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        d.setAttempts((d.getAttempts() == null ? 0 : d.getAttempts()) + 1);
        d.setResponseCode(code);
        if (code >= 200 && code < 300) {
            d.setStatus(EventDeliveryEntity.ST_SUCCESS);
            d.setDeliveredAt(LocalDateTime.now());
            d.setNextRetryAt(null);
            d.setLastError(null);
        } else {
            String detail = error != null ? error : "HTTP " + code;
            if (d.getAttempts() >= (d.getMaxAttempts() == null ? 5 : d.getMaxAttempts())) {
                markDeadOrError(d, detail);
            } else {
                d.setStatus(EventDeliveryEntity.ST_RETRYING);
                d.setLastError(truncate(detail));
                d.setNextRetryAt(LocalDateTime.now().plusMinutes(backoffMinutes(d.getAttempts())));
            }
        }
        persist(d);
        return d;
    }

    /**
     * 持久化投递状态。必须用 UpdateWrapper：MP 的 updateById 默认跳过 null 字段，
     * 成功路径清空 next_retry_at / last_error 会静默失败；DATETIME 秒级四舍五入也需要显式控制。
     */
    private void persist(EventDeliveryEntity d) {
        deliveryMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<EventDeliveryEntity>()
                .set("status", d.getStatus())
                .set("attempts", d.getAttempts())
                .set("next_retry_at", d.getNextRetryAt())
                .set("last_error", d.getLastError())
                .set("response_code", d.getResponseCode())
                .set("delivered_at", d.getDeliveredAt())
                .eq("id", d.getId()));
    }

    private void markDeadOrError(EventDeliveryEntity d, String detail) {
        d.setStatus(EventDeliveryEntity.ST_DEAD);
        d.setLastError(truncate(detail));
        d.setNextRetryAt(null);
    }

    private int backoffMinutes(int attempts) {
        int idx = Math.min(attempts, BACKOFF_MINUTES.length) - 1;
        return BACKOFF_MINUTES[Math.max(0, idx)];
    }

    private String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() > 480 ? s.substring(0, 480) + "…" : s;
    }

    /** HTTP 投递（protected 便于测试替身覆盖）。返回响应码；网络异常抛给调用方。 */
    protected int postPayload(String url, String secret, String body, Long eventId, String eventType)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("X-Event-Id", String.valueOf(eventId))
                .header("X-Event-Type", String.valueOf(eventType))
                .POST(HttpRequest.BodyPublishers.ofString(body == null ? "{}" : body, StandardCharsets.UTF_8));
        if (secret != null && !secret.isBlank()) {
            builder.header("X-Event-Signature", hmacSha256(secret, body == null ? "{}" : body));
        }
        HttpResponse<String> resp = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return resp.statusCode();
    }

    public static String hmacSha256(String secret, String body) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    /** 供控制台展示：掩码密钥。 */
    public static String maskSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            return "";
        }
        return secret.length() <= 4 ? "****" : secret.substring(0, 2) + "****" + secret.substring(secret.length() - 2);
    }

    // ---------------- 投递记录查询 ----------------

    public List<EventDeliveryEntity> listDeliveries(Long subscriptionId, Integer status, int limit) {
        LambdaQueryWrapper<EventDeliveryEntity> qw = new LambdaQueryWrapper<>();
        if (subscriptionId != null) {
            qw.eq(EventDeliveryEntity::getSubscriptionId, subscriptionId);
        }
        if (status != null) {
            qw.eq(EventDeliveryEntity::getStatus, status);
        }
        qw.orderByDesc(EventDeliveryEntity::getId).last("LIMIT " + Math.min(Math.max(limit, 1), 500));
        return deliveryMapper.selectList(qw);
    }

    public EventDeliveryEntity getDelivery(Long id) {
        return deliveryMapper.selectById(id);
    }

    /** 按状态计数，供控制台徽标。 */
    public Map<Integer, Long> deliveryStats() {
        return deliveryMapper.selectList(new LambdaQueryWrapper<EventDeliveryEntity>()
                        .select(EventDeliveryEntity::getStatus))
                .stream()
                .collect(Collectors.groupingBy(EventDeliveryEntity::getStatus, Collectors.counting()));
    }
}
