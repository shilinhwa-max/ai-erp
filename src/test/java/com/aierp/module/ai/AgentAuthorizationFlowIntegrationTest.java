package com.aierp.module.ai;

import com.aierp.common.security.AuthUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.ai.entity.AiAgentActionEntity;
import com.aierp.module.ai.mapper.AiAgentActionMapper;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.entity.WarehouseEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.base.mapper.WarehouseMapper;
import com.aierp.module.purchase.dto.PurOrderSaveReq;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.purchase.service.PurchaseService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * V17 阶段 C 验收：Agent 授权机制端到端——
 * 授权目录/更新（收紧）→ 待确认动作（queued）→ 人工确认执行 R3 提交（executed）→ 拒绝路径（rejected）→ 状态机保护（409）。
 * 全程 @Transactional 回滚；LLM 不参与（工具循环的授权决策由 AiAgentServiceTest 单测覆盖）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=agent-auth-flow-secret-0123456789abcdef01234567"
})
@Transactional
class AgentAuthorizationFlowIntegrationTest {

    private static final ObjectMapper M = new ObjectMapper();

    @Autowired MockMvc mockMvc;
    @Autowired AiAgentActionMapper actionMapper;
    @Autowired PurOrderMapper orderMapper;
    @Autowired MaterialMapper materialMapper;
    @Autowired SupplierMapper supplierMapper;
    @Autowired WarehouseMapper warehouseMapper;
    @Autowired PurchaseService purchaseService;
    @Autowired JwtUtil jwtUtil;

    private String token;
    private Long orderId;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
        token = jwtUtil.createToken(1L, "admin", List.of("ADMIN"), List.of("*"));

        MaterialEntity m = new MaterialEntity();
        m.setCode("AG-M1");
        m.setName("Agent 验收物料");
        m.setCostPrice(new BigDecimal("8"));
        m.setStatus(1);
        materialMapper.insert(m);

        SupplierEntity s = new SupplierEntity();
        s.setCode("AG-S1");
        s.setName("Agent 验收供应商");
        s.setStatus(1);
        supplierMapper.insert(s);

        WarehouseEntity w = new WarehouseEntity();
        w.setCode("AG-W1");
        w.setName("Agent 验收仓库");
        w.setStatus(1);
        warehouseMapper.insert(w);

        PurOrderSaveReq req = new PurOrderSaveReq();
        req.setSupplierId(s.getId());
        req.setWarehouseId(w.getId());
        PurOrderSaveReq.Item item = new PurOrderSaveReq.Item();
        item.setMaterialId(m.getId());
        item.setQty(new BigDecimal("3"));
        item.setPrice(new BigDecimal("8"));
        req.setItems(List.of(item));
        orderId = purchaseService.createOrder(req);
        assertEquals("draft", orderMapper.selectById(orderId).getStatus());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Long queueAction(String toolName, String args) {
        AiAgentActionEntity a = new AiAgentActionEntity();
        a.setUserId(1L);
        a.setConversationId(990001L);
        a.setToolName(toolName);
        a.setRiskLevel(3);
        a.setArgsJson(args);
        a.setDecision("queued");
        a.setReason("R3 高风险动作：强制人工确认（授权不可放开）");
        a.setCreatedAt(LocalDateTime.now());
        actionMapper.insert(a);
        return a.getId();
    }

    @Test
    void grantCatalogAndUpsertTightensOnly() throws Exception {
        String catalog = mockMvc.perform(get("/api/ai/agent/catalog").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(catalog.contains("query_metrics"), "catalog 必须含注册工具");
        assertTrue(catalog.contains("submit_purchase_order"), "catalog 必须含 R3 工具");
        assertTrue(catalog.contains("forcedConfirm"), "catalog 必须含 forcedConfirm 标记");

        String deny = mockMvc.perform(put("/api/ai/agent/grants/query_metrics")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allowed\":false}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var n = M.readTree(deny);
        assertEquals(200, n.path("code").asInt());
        assertEquals(false, n.path("data").path("allowed").asBoolean());
        assertEquals(true, n.path("data").path("customized").asBoolean());

        // 恢复默认，避免污染同库其它用例（本用例事务会回滚，此处仅为断言完整）
        mockMvc.perform(put("/api/ai/agent/grants/query_metrics")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allowed\":true}"))
                .andExpect(status().isOk());
    }

    @Test
    void queuedR3ActionConfirmedExecutesSubmit() throws Exception {
        Long actionId = queueAction("submit_purchase_order", "{\"orderId\":" + orderId + ",\"reason\":\"验收提交\"}");

        String resp = mockMvc.perform(post("/api/ai/agent/actions/" + actionId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var n = M.readTree(resp);
        assertEquals(200, n.path("code").asInt(), "确认失败: " + resp);
        assertEquals("executed", n.path("data").path("status").asText());
        assertEquals("submitted", n.path("data").path("result").path("newStatus").asText());

        AiAgentActionEntity action = actionMapper.selectById(actionId);
        assertEquals("executed", action.getDecision());
        assertEquals(1L, action.getDecidedBy());
        assertEquals("submitted", orderMapper.selectById(orderId).getStatus());

        // 状态机保护：已执行动作不可二次确认
        String again = mockMvc.perform(post("/api/ai/agent/actions/" + actionId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(again.contains("\"code\":409"), "二次确认必须 409: " + again);
    }

    @Test
    void queuedActionRejectedStaysDraft() throws Exception {
        Long actionId = queueAction("submit_purchase_order", "{\"orderId\":" + orderId + "}");

        String resp = mockMvc.perform(post("/api/ai/agent/actions/" + actionId + "/reject")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"不需要\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(resp.contains("rejected"), resp);

        AiAgentActionEntity action = actionMapper.selectById(actionId);
        assertEquals("rejected", action.getDecision());
        assertEquals("draft", orderMapper.selectById(orderId).getStatus(), "拒绝后订单必须保持 draft");
    }

    @Test
    void confirmToolFailureMarksActionFailed() throws Exception {
        // 非 draft 单不可提交：先把订单提交，再排队同单提交动作 → 确认时应 failed（409）且动作落 failed
        purchaseService.transition(orderId, com.aierp.common.doc.DocStateMachine.SUBMITTED, 1L);
        Long actionId = queueAction("submit_purchase_order", "{\"orderId\":" + orderId + "}");

        String resp = mockMvc.perform(post("/api/ai/agent/actions/" + actionId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(resp.contains("\"code\":409"), resp);
        assertEquals("failed", actionMapper.selectById(actionId).getDecision());
    }
}
