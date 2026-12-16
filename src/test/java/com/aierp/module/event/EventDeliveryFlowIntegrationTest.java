package com.aierp.module.event;

import com.aierp.common.security.AuthUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.event.entity.EventDeliveryEntity;
import com.aierp.module.event.entity.EventSubscriptionEntity;
import com.aierp.module.event.mapper.EventDeliveryMapper;
import com.aierp.module.event.mapper.EventSubscriptionMapper;
import com.aierp.module.event.service.EventSubscriptionService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * V31 事件投递闭环端到端（真实 MySQL aierp_dsl_it + 本地 HttpServer 桩）：
 * 发布事件 → 匹配订阅生成投递记录 → 首次投递成功（含签名头校验）/
 * 失败指数退避重试 → 达到上限死信 → 改地址后手动重试成功 → REST 端点与密钥掩码。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=event-flow-secret-0123456789abcdef012345",
        // 关闭定时重试扫描：否则 20s 后调度器会抢在断言前消费一次投递，attempts 计数不确定
        "aierp.event.retry-job.enabled=false"
})
@Transactional
class EventDeliveryFlowIntegrationTest {

    private static final ObjectMapper M = new ObjectMapper();
    private static final String SECRET = "it-secret";

    @Autowired MockMvc mockMvc;
    @Autowired EventSubscriptionService subscriptionService;
    @Autowired EventSubscriptionMapper subscriptionMapper;
    @Autowired EventDeliveryMapper deliveryMapper;
    @Autowired com.aierp.common.doc.EventPublisher eventPublisher;
    @Autowired JwtUtil jwtUtil;

    private String token;
    private HttpServer stub;
    private final ConcurrentLinkedQueue<StubHit> hits = new ConcurrentLinkedQueue<>();

    record StubHit(String path, String signature, String eventType, String body) {
    }

    @BeforeEach
    void setUp() throws Exception {
        deliveryMapper.delete(new LambdaQueryWrapper<>());
        subscriptionMapper.delete(new LambdaQueryWrapper<>());
        hits.clear();
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/ok", ex -> respond(ex, 200));
        stub.createContext("/fail", ex -> respond(ex, 500));
        stub.setExecutor(null);
        stub.start();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
        token = jwtUtil.createToken(1L, "admin", List.of("ADMIN"), List.of("*"));
    }

    private void respond(com.sun.net.httpserver.HttpExchange ex, int code) throws java.io.IOException {
        byte[] body = ex.getRequestBody().readAllBytes();
        hits.add(new StubHit(ex.getRequestURI().getPath(),
                ex.getRequestHeaders().getFirst("X-Event-Signature"),
                ex.getRequestHeaders().getFirst("X-Event-Type"),
                new String(body, StandardCharsets.UTF_8)));
        byte[] resp = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(code, resp.length);
        ex.getResponseBody().write(resp);
        ex.close();
    }

    @AfterEach
    void tearDown() {
        if (stub != null) {
            stub.stop(0);
        }
    }

    private String stubUrl(String path) {
        return "http://127.0.0.1:" + stub.getAddress().getPort() + path;
    }

    private EventSubscriptionEntity newSub(String name, String types, String path, int maxAttempts) {
        EventSubscriptionEntity s = new EventSubscriptionEntity();
        s.setName(name);
        s.setEventTypes(types);
        s.setTargetUrl(stubUrl(path));
        s.setSecret(SECRET);
        s.setMaxAttempts(maxAttempts);
        return subscriptionService.saveSubscription(s);
    }

    private List<EventDeliveryEntity> deliveries() {
        return deliveryMapper.selectList(new LambdaQueryWrapper<EventDeliveryEntity>()
                .orderByAsc(EventDeliveryEntity::getId));
    }

    @Test
    void publishDeliversToMatchingSubscriptions_withSignature() throws Exception {
        newSub("全量订阅", "*", "/ok", 5);
        newSub("不匹配订阅", "pur_order", "/ok", 5);

        eventPublisher.publish("mfg", "issue", 1L, "created", "IT 领料单 IT-1 已创建",
                Map.of("docNo", "IT-1"));
        // 测试运行在事务内，afterCommit 不触发；显式调用与定时任务同一入口
        int attempted = subscriptionService.attemptDue(50);
        assertEquals(1, attempted, "仅全量订阅应生成投递");

        List<EventDeliveryEntity> list = deliveries();
        assertEquals(1, list.size());
        EventDeliveryEntity d = list.get(0);
        assertEquals(EventDeliveryEntity.ST_SUCCESS, d.getStatus());
        assertEquals(1, d.getAttempts());
        assertNotNull(d.getDeliveredAt());
        assertNull(d.getNextRetryAt());

        StubHit hit = hits.stream().filter(h -> h.path().equals("/ok")).findFirst().orElse(null);
        assertNotNull(hit, "桩应收到 /ok 投递");
        assertEquals("issue", hit.eventType());
        JsonNode sent = M.readTree(hit.body());
        // payload 为内嵌 JSON 字符串（与 biz_event.payload 一致），需二次解析
        JsonNode inner = sent.path("payload").isTextual()
                ? M.readTree(sent.path("payload").asText()) : sent.path("payload");
        assertEquals("IT-1", inner.path("docNo").asText());
        // 签名校验：X-Event-Signature == HMAC-SHA256(secret, body)
        assertEquals(EventSubscriptionService.hmacSha256(SECRET, hit.body()), hit.signature());
    }

    @Test
    void failureRetriesWithBackoff_thenDead_thenManualRetrySucceedsAfterUrlFix() {
        EventSubscriptionEntity sub = newSub("故障订阅", "*", "/fail", 2);

        eventPublisher.publish("sale", "sal_order", 2L, "posted", "IT 销售订单", null);
        subscriptionService.attemptDue(50);
        EventDeliveryEntity d = deliveries().get(0);
        assertEquals(EventDeliveryEntity.ST_RETRYING, d.getStatus());
        assertEquals(1, d.getAttempts());
        assertEquals(500, d.getResponseCode());
        assertNotNull(d.getNextRetryAt());
        assertTrue(d.getLastError().contains("HTTP 500"));

        // 第二次尝试达到 maxAttempts=2 → 死信。
        // 退避（1 分钟）内不会被定时扫描拾取，先把 next_retry_at 拨到当下模拟到期。
        // 必须回拨 2 秒：next_retry_at 是 DATETIME（秒级），直接写 now() 可能被四舍五入到下一秒，
        // 导致 attemptDue 的 next_retry_at <= now 条件偶发不成立（历史偶发失败的根因）。
        deliveryMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<EventDeliveryEntity>()
                .set("next_retry_at", LocalDateTime.now().minusSeconds(2)).eq("id", d.getId()));
        subscriptionService.attemptDue(50);
        d = deliveries().get(0);
        assertEquals(EventDeliveryEntity.ST_DEAD, d.getStatus());
        assertEquals(2, d.getAttempts(), "第二次尝试应累加到 2（若为 1 说明重试走了提前返回分支）");
        assertNull(d.getNextRetryAt());

        // 修正目标地址后手动重试 → 成功
        EventSubscriptionEntity fix = new EventSubscriptionEntity();
        fix.setName(sub.getName());
        fix.setEventTypes(sub.getEventTypes());
        fix.setTargetUrl(stubUrl("/ok"));
        subscriptionService.updateSubscription(sub.getId(), fix);

        EventDeliveryEntity retried = subscriptionService.manualRetry(d.getId());
        assertEquals(EventDeliveryEntity.ST_SUCCESS, retried.getStatus());
        assertEquals(3, retried.getAttempts());
        assertTrue(hits.stream().anyMatch(h -> h.path().equals("/ok")));
    }

    @Test
    void noMatchingSubscription_createsNoDelivery() {
        newSub("仅采购", "pur_order", "/ok", 5);
        eventPublisher.publish("mfg", "issue", 3L, "created", "无人监听", null);
        subscriptionService.attemptDue(50);
        assertTrue(deliveries().isEmpty());
    }

    @Test
    void subscriptionsApi_masksSecretAndDeliveryStats() throws Exception {
        newSub("接口订阅", "*", "/ok", 5);
        eventPublisher.publish("mfg", "issue", 4L, "created", "统计事件", null);
        subscriptionService.attemptDue(50);

        MvcResult res = mockMvc.perform(get("/api/events/subscriptions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode body = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(200, body.path("code").asInt());
        JsonNode first = body.path("data").get(0);
        assertEquals("it****et", first.path("secret").asText(), "出参密钥必须掩码");

        res = mockMvc.perform(get("/api/events/deliveries/stats")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        body = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(1, body.path("data").path("1").asInt(), "1 条成功投递");
    }

    @Test
    void retryEndpoint_rejectsUnknownId() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/events/deliveries/999999/retry")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        JsonNode body = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(404, body.path("code").asInt(), "不存在 ID 返回 404 业务码");
        assertTrue(body.path("message").asText().contains("不存在"));
    }
}
