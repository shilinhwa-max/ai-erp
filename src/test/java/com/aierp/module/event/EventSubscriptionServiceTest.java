package com.aierp.module.event;

import com.aierp.common.exception.BizException;
import com.aierp.module.event.entity.BizEventEntity;
import com.aierp.module.event.entity.EventDeliveryEntity;
import com.aierp.module.event.entity.EventSubscriptionEntity;
import com.aierp.module.event.mapper.EventDeliveryMapper;
import com.aierp.module.event.mapper.EventSubscriptionMapper;
import com.aierp.module.event.service.EventSubscriptionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * V31 事件订阅与投递单测：匹配规则、注册分发、重试退避、死信、手动重试、HMAC 签名。
 * HTTP 投递通过覆盖 {@code postPayload} 桩替换，不起真实网络。
 */
class EventSubscriptionServiceTest {

    private EventSubscriptionMapper subMapper;
    private EventDeliveryMapper dlvMapper;
    private StubEventSubscriptionService service;

    /** 可桩控 HTTP 响应的测试替身 */
    static class StubEventSubscriptionService extends EventSubscriptionService {
        int code = 200;
        Exception error;

        StubEventSubscriptionService(EventSubscriptionMapper s, EventDeliveryMapper d) {
            super(s, d, new ObjectMapper());
        }

        @Override
        protected int postPayload(String url, String secret, String body, Long eventId, String eventType) {
            if (error != null) {
                throw new RuntimeException(error);
            }
            return code;
        }
    }

    @BeforeEach
    void setUp() {
        subMapper = mock(EventSubscriptionMapper.class);
        dlvMapper = mock(EventDeliveryMapper.class);
        // deliver() 经 UpdateWrapper 持久化（updateById 跳 null 的规避），此处桩掉两种写路径
        lenient().when(dlvMapper.update(org.mockito.ArgumentMatchers.nullable(EventDeliveryEntity.class),
                org.mockito.ArgumentMatchers.any())).thenReturn(1);
        service = new StubEventSubscriptionService(subMapper, dlvMapper);
    }

    private EventSubscriptionEntity sub(Long id, String name, String types, String url,
                                        Integer max, Integer status) {
        EventSubscriptionEntity s = new EventSubscriptionEntity();
        s.setId(id);
        s.setName(name);
        s.setEventTypes(types);
        s.setTargetUrl(url);
        s.setMaxAttempts(max);
        s.setStatus(status);
        s.setSecret("");
        return s;
    }

    private BizEventEntity event(Long id, String docType) {
        BizEventEntity e = new BizEventEntity();
        e.setId(id);
        e.setModule("mfg");
        e.setDocType(docType);
        e.setDocId(99L);
        e.setAction("posted");
        e.setSummary("测试事件");
        e.setOccurredAt(LocalDateTime.now());
        return e;
    }

    @Test
    void matches_wildcard_list_and_disabled() {
        assertTrue(service.matches(sub(1L, "全量", "*", "http://x", 5, 1), "pur_order"));
        assertTrue(service.matches(sub(1L, "列表", " pur_order , sal_order ", "http://x", 5, 1), "sal_order"));
        assertFalse(service.matches(sub(1L, "列表", "pur_order", "http://x", 5, 1), "sal_order"));
        assertFalse(service.matches(sub(1L, "停用", "*", "http://x", 5, 0), "pur_order"));
    }

    @Test
    void saveSubscription_validates_and_defaults() {
        EventSubscriptionEntity req = new EventSubscriptionEntity();
        req.setName("订单推送");
        req.setTargetUrl("http://127.0.0.1:9/hook");
        when(subMapper.insert(any(EventSubscriptionEntity.class))).thenAnswer(i -> {
            i.getArgument(0, EventSubscriptionEntity.class).setId(7L);
            return 1;
        });
        EventSubscriptionEntity saved = service.saveSubscription(req);
        assertEquals(7L, saved.getId());
        assertEquals(1, saved.getStatus());
        assertEquals(5, saved.getMaxAttempts());
        assertEquals("", saved.getSecret());

        EventSubscriptionEntity bad = new EventSubscriptionEntity();
        bad.setName("x");
        bad.setTargetUrl("ftp://nope");
        assertThrows(BizException.class, () -> service.saveSubscription(bad));

        EventSubscriptionEntity noName = new EventSubscriptionEntity();
        noName.setTargetUrl("http://x");
        assertThrows(BizException.class, () -> service.saveSubscription(noName));
    }

    @Test
    void updateSubscription_blankSecretKeepsOriginal() {
        EventSubscriptionEntity existing = sub(3L, "旧", "*", "http://x", 5, 1);
        existing.setSecret("old-secret");
        when(subMapper.selectById(3L)).thenReturn(existing);
        EventSubscriptionEntity req = new EventSubscriptionEntity();
        req.setName("新");
        req.setEventTypes("pur_order");
        req.setTargetUrl("http://y");
        req.setSecret("");
        req.setMaxAttempts(3);
        EventSubscriptionEntity updated = service.updateSubscription(3L, req);
        assertEquals("新", updated.getName());
        assertEquals("old-secret", updated.getSecret());
        assertEquals(3, updated.getMaxAttempts());
    }

    @Test
    void registerDeliveries_onlyMatching_andAttemptsImmediatelyWithoutTx() {
        when(subMapper.selectList(any())).thenReturn(List.of(
                sub(1L, "全量", "*", "http://ok", 5, 1),
                sub(2L, "订单", "pur_order,sal_order", "http://x", 5, 1),
                sub(3L, "领料", "issue", "http://ok", 5, 1),
                sub(4L, "停用", "*", "http://x", 5, 0)));
        ArgumentCaptor<EventDeliveryEntity> insertCap = ArgumentCaptor.forClass(EventDeliveryEntity.class);
        when(dlvMapper.insert(insertCap.capture())).thenReturn(1);
        when(subMapper.selectById(anyLong())).thenAnswer(i -> {
            long id = i.getArgument(0, Long.class);
            return sub(id, "s" + id, "*", "http://ok", 5, 1);
        });
        when(dlvMapper.selectList(any())).thenAnswer(i -> {
            // attemptDue 查询返回刚插入的记录
            return insertCap.getAllValues().stream()
                    .filter(d -> d.getStatus() == EventDeliveryEntity.ST_PENDING
                            || d.getStatus() == EventDeliveryEntity.ST_RETRYING)
                    .toList();
        });
        when(dlvMapper.updateById(any(EventDeliveryEntity.class))).thenReturn(1);

        service.registerDeliveries(event(100L, "issue"));

        // 全量 + 领料 命中；订单（不匹配 issue）与停用不投递
        assertEquals(2, insertCap.getAllValues().size());
        assertTrue(insertCap.getAllValues().stream().allMatch(d -> d.getEventType().equals("issue")));
        // 无事务 → 立即尝试投递，桩返回 200 → 全部成功
        assertTrue(insertCap.getAllValues().stream().allMatch(d -> d.getStatus() == EventDeliveryEntity.ST_SUCCESS));
        assertEquals(1, insertCap.getAllValues().get(0).getAttempts());
    }

    @Test
    void deliver_failureSchedulesRetry_thenDead() {
        EventDeliveryEntity d = new EventDeliveryEntity();
        d.setId(50L);
        d.setSubscriptionId(1L);
        d.setMaxAttempts(3);
        d.setAttempts(0);
        d.setPayload("{}");
        when(subMapper.selectById(1L)).thenReturn(sub(1L, "s", "*", "http://ok", 3, 1));
        when(dlvMapper.updateById(any(EventDeliveryEntity.class))).thenReturn(1);

        service.code = 500;
        service.deliver(d);
        assertEquals(EventDeliveryEntity.ST_RETRYING, d.getStatus());
        assertEquals(1, d.getAttempts());
        assertEquals(500, d.getResponseCode());
        assertNotNull(d.getNextRetryAt());
        assertTrue(d.getNextRetryAt().isAfter(LocalDateTime.now().plusSeconds(30)));

        // 第二次失败：attempts=2，退避 5 分钟
        service.deliver(d);
        assertEquals(2, d.getAttempts());
        assertTrue(d.getNextRetryAt().isAfter(LocalDateTime.now().plusMinutes(4)));

        // 第三次失败：达到 maxAttempts=3 → 死信
        service.deliver(d);
        assertEquals(EventDeliveryEntity.ST_DEAD, d.getStatus());
        assertNull(d.getNextRetryAt());
    }

    @Test
    void deliver_networkErrorCountsAsFailure() {
        EventDeliveryEntity d = new EventDeliveryEntity();
        d.setId(51L);
        d.setSubscriptionId(1L);
        d.setMaxAttempts(5);
        d.setAttempts(0);
        when(subMapper.selectById(1L)).thenReturn(sub(1L, "s", "*", "http://ok", 5, 1));
        when(dlvMapper.updateById(any(EventDeliveryEntity.class))).thenReturn(1);

        service.error = new java.net.ConnectException("connection refused");
        service.deliver(d);
        assertEquals(EventDeliveryEntity.ST_RETRYING, d.getStatus());
        assertTrue(d.getLastError().contains("ConnectException"));
    }

    @Test
    void deliver_disabledSubscriptionGoesDead() {
        EventDeliveryEntity d = new EventDeliveryEntity();
        d.setId(52L);
        d.setSubscriptionId(1L);
        d.setMaxAttempts(5);
        d.setAttempts(0);
        when(subMapper.selectById(1L)).thenReturn(sub(1L, "s", "*", "http://ok", 5, 0));
        when(dlvMapper.updateById(any(EventDeliveryEntity.class))).thenReturn(1);
        service.deliver(d);
        assertEquals(EventDeliveryEntity.ST_DEAD, d.getStatus());
        assertTrue(d.getLastError().contains("停用"));
    }

    @Test
    void manualRetry_resetsAndDelivers() {
        EventDeliveryEntity dead = new EventDeliveryEntity();
        dead.setId(60L);
        dead.setSubscriptionId(1L);
        dead.setMaxAttempts(5);
        dead.setAttempts(5);
        dead.setStatus(EventDeliveryEntity.ST_DEAD);
        when(dlvMapper.selectById(60L)).thenReturn(dead);
        when(subMapper.selectById(1L)).thenReturn(sub(1L, "s", "*", "http://ok", 5, 1));
        when(dlvMapper.updateById(any(EventDeliveryEntity.class))).thenReturn(1);

        service.code = 200;
        service.manualRetry(60L);
        assertEquals(EventDeliveryEntity.ST_SUCCESS, dead.getStatus());
        assertEquals(6, dead.getAttempts());
        assertNotNull(dead.getDeliveredAt());
    }

    @Test
    void hmacSha256_knownVector() throws Exception {
        // RFC 2202 / Wikipedia 测试向量
        String sig = EventSubscriptionService.hmacSha256("key",
                "The quick brown fox jumps over the lazy dog");
        assertEquals("f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8", sig);
    }

    @Test
    void maskSecret() {
        assertEquals("", EventSubscriptionService.maskSecret(null));
        assertEquals("", EventSubscriptionService.maskSecret(""));
        assertEquals("****", EventSubscriptionService.maskSecret("abcd"));
        assertEquals("ab****yz", EventSubscriptionService.maskSecret("abcdefghyz"));
    }
}
