package com.aierp.module.ai;

import com.aierp.common.security.AuthUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.ai.entity.AiTaskEntity;
import com.aierp.module.ai.mapper.AiTaskMapper;
import com.aierp.module.ai.tool.ToolContext;
import com.aierp.module.ai.tool.ToolRegistry;
import com.aierp.module.ai.tool.ToolResult;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.entity.WarehouseEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.base.mapper.SupplierMapper;
import com.aierp.module.base.mapper.WarehouseMapper;
import com.aierp.module.purchase.mapper.PurOrderMapper;
import com.aierp.module.system.entity.SysAuditLog;
import com.aierp.module.system.mapper.SysAuditLogMapper;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * E07：端到端闭环验收（标准案例，不依赖外部 LLM）——
 * 风险分析(E03) → 生成采购草稿(E04/R2 draft) → 人工确认执行(E05 审计) → 执行后重算风险(E06)。
 * 全程 @Transactional 回滚，不污染业务库；口径以 docs/06 为准。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=closed-loop-acceptance-secret-0123456789abcdef0123"
})
@Transactional
class ClosedLoopAcceptanceTest {

    private static final ObjectMapper M = new ObjectMapper();

    @Autowired MockMvc mockMvc;
    @Autowired ToolRegistry toolRegistry;
    @Autowired AiTaskMapper taskMapper;
    @Autowired PurOrderMapper orderMapper;
    @Autowired MaterialMapper materialMapper;
    @Autowired SupplierMapper supplierMapper;
    @Autowired WarehouseMapper warehouseMapper;
    @Autowired SysAuditLogMapper auditLogMapper;
    @Autowired JwtUtil jwtUtil;
    @Autowired com.aierp.module.sale.mapper.SalOrderMapper saleOrderMapper;
    @Autowired com.aierp.module.sale.mapper.SalOrderItemMapper saleOrderItemMapper;
    @Autowired com.aierp.module.base.mapper.CustomerMapper customerMapper;

    private String token;
    private Long materialId;

    @BeforeEach
    void setUp() {
        asAdmin();
        token = jwtUtil.createToken(1L, "admin", List.of("ADMIN"), List.of("*"));

        MaterialEntity m = new MaterialEntity();
        m.setCode("E2E-M1");
        m.setName("闭环验收物料");
        m.setCostPrice(new BigDecimal("10"));
        m.setStatus(1);
        materialMapper.insert(m);
        materialId = m.getId();

        SupplierEntity s = new SupplierEntity();
        s.setCode("E2E-S1");
        s.setName("闭环验收供应商");
        s.setStatus(1);
        supplierMapper.insert(s);

        WarehouseEntity w = new WarehouseEntity();
        w.setCode("E2E-W1");
        w.setName("闭环验收仓库");
        w.setStatus(1);
        warehouseMapper.insert(w);

        // 种子：客户 + 已审核销售订单（保证执行前/后风险分析都有对象，不触发 404）
        com.aierp.module.base.entity.CustomerEntity cust = new com.aierp.module.base.entity.CustomerEntity();
        cust.setCode("E2E-C1");
        cust.setName("闭环验收客户");
        cust.setStatus(1);
        customerMapper.insert(cust);
        com.aierp.module.sale.entity.SalOrderEntity so = new com.aierp.module.sale.entity.SalOrderEntity();
        so.setDocNo("E2E-SO1");
        so.setCustomerId(cust.getId());
        so.setWarehouseId(w.getId());
        so.setOrderDate(java.time.LocalDate.now());
        so.setStatus("approved");
        so.setExpectDate(java.time.LocalDate.now().plusDays(3));
        so.setTotalAmount(new BigDecimal("100"));
        saleOrderMapper.insert(so);
        com.aierp.module.sale.entity.SalOrderItemEntity soi = new com.aierp.module.sale.entity.SalOrderItemEntity();
        soi.setOrderId(so.getId());
        soi.setLineNo(1);
        soi.setMaterialId(materialId);
        soi.setQty(new BigDecimal("10"));
        soi.setQtyDelivered(BigDecimal.ZERO);
        saleOrderItemMapper.insert(soi);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    /** MockMvc 安全过滤器链结束会清空 SecurityContext，工具直调前需重新注入。 */
    private void asAdmin() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @Test
    void riskToDraftToConfirmToRecalculateClosedLoop() throws Exception {
        // ---- 1. 执行前：交付风险解释与证据展示（E03，确定性）----
        String riskBefore = mockMvc.perform(get("/api/ai/delivery-risk")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(riskBefore.contains("\"calc\""), "E03 响应必须含口径 calc");
        assertTrue(riskBefore.contains("未清量"), "calc 必须引用未清量口径");
        assertTrue(riskBefore.contains("confidence"), "必须含证据置信度");
        assertTrue(riskBefore.contains("sal_order"), "必须含数据来源 sources");
        assertTrue(riskBefore.contains("inTransitDefinition"), "必须含在途口径定义（C06）");

        // ---- 2. 生成采购建议草稿（E04，R2 draft，AI 不得越过 draft）----
        asAdmin(); // 重新注入：MockMvc 请求过滤器链清空了 SecurityContext
        ToolContext ctx = new ToolContext(1L, "admin", null, 990001L);
        String args = "{\"materialId\":" + materialId + ",\"qty\":5,\"reason\":\"E07 闭环验收补货\"}";
        ToolResult r1 = toolRegistry.execute("create_purchase_draft", args, ctx);
        com.fasterxml.jackson.databind.JsonNode draft = M.readTree(r1.dataJson());
        long orderId = draft.path("orderId").asLong();
        long taskId = draft.path("taskId").asLong();
        assertEquals("draft", draft.path("status").asText(), "E04 草稿状态必须为 draft");
        assertEquals("draft", orderMapper.selectById(orderId).getStatus());
        // R2+ 必须幂等：同参数重复调用返回原草稿
        ToolResult r2 = toolRegistry.execute("create_purchase_draft", args, ctx);
        assertEquals(taskId, M.readTree(r2.dataJson()).path("taskId").asLong(), "重复调用必须幂等命中");
        assertTrue(r1.evidenceJson().contains("calc"), "工具证据必须含口径");

        // ---- 3. 人工确认执行（E05 审计 + E06 附带重算）----
        String confirm = mockMvc.perform(post("/api/ai/tasks/" + taskId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        com.fasterxml.jackson.databind.JsonNode c = M.readTree(confirm);
        assertEquals(200, c.path("code").asInt(), "确认失败: " + confirm);
        assertEquals("submitted", c.path("data").path("newStatus").asText());
        assertNotNull(c.path("data").path("deliveryRiskAfter"), "E06 确认响应必须附执行后重算风险");
        assertTrue(c.path("data").path("deliveryRiskAfter").path("calc").asText().contains("在途"),
                "E06 重算必须使用同一口径文本");
        AiTaskEntity task = taskMapper.selectById(taskId);
        assertEquals("confirmed", task.getStatus());
        assertEquals("submitted", orderMapper.selectById(orderId).getStatus());

        // ---- 4. E05 审计留痕：AI 执行确认 + 业务审批迁移都有记录 ----
        List<SysAuditLog> aiAudit = auditLogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysAuditLog>()
                        .eq(SysAuditLog::getModule, "ai")
                        .eq(SysAuditLog::getAction, "confirmTask"));
        assertTrue(aiAudit.stream().anyMatch(a -> String.valueOf(taskId).equals(a.getTargetId())),
                "AI 任务确认必须落审计");
        List<SysAuditLog> purAudit = auditLogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysAuditLog>()
                        .eq(SysAuditLog::getModule, "purchase")
                        .eq(SysAuditLog::getAction, "transition"));
        assertTrue(purAudit.stream().anyMatch(a -> String.valueOf(orderId).equals(a.getTargetId())),
                "采购审批迁移必须落审计");

        // ---- 5. 执行后重算通道仍可用（E06 复算入口 = 同一确定性端点）----
        String riskAfter = mockMvc.perform(get("/api/ai/delivery-risk")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(riskAfter.contains("\"calc\""));
        assertTrue(riskAfter.contains("analyzedOrders"));

        // ---- 6. 非法二次确认必须 409（状态机保护）----
        mockMvc.perform(post("/api/ai/tasks/" + taskId + "/confirm")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(result -> assertTrue(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8).contains("\"code\":409")));
    }
}
