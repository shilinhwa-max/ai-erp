package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.AuthUser;
import com.aierp.module.ai.entity.AiAgentActionEntity;
import com.aierp.module.ai.entity.AiAgentGrantEntity;
import com.aierp.module.ai.mapper.AiAgentActionMapper;
import com.aierp.module.ai.mapper.AiAgentGrantMapper;
import com.aierp.module.ai.tool.ToolContext;
import com.aierp.module.ai.tool.ToolRegistry;
import com.aierp.module.ai.tool.ToolResult;
import com.aierp.module.ai.tool.ToolSpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * V17 阶段 C：Agent 授权决策 / 确认队列 / 动作审计单测。
 */
@ExtendWith(MockitoExtension.class)
class AiAgentServiceTest {

    @Mock AiAgentGrantMapper grantMapper;
    @Mock AiAgentActionMapper actionMapper;
    @Mock ToolRegistry toolRegistry;

    private AiAgentService service;

    @BeforeEach
    void setUp() {
        service = new AiAgentService(grantMapper, actionMapper, toolRegistry);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static ToolSpec spec(int risk) {
        ToolSpec s = new ToolSpec("t1", "测试工具", risk, "{\"type\":\"object\"}");
        s.setRequiresHumanApproval(risk >= ToolSpec.R3);
        return s;
    }

    private static AiAgentGrantEntity grant(Integer allowed, Integer confirm, BigDecimal max, Integer daily) {
        AiAgentGrantEntity g = new AiAgentGrantEntity();
        g.setId(1L);
        g.setUserId(1L);
        g.setToolName("t1");
        g.setIsAllowed(allowed);
        g.setRequireConfirm(confirm);
        g.setMaxAmount(max);
        g.setDailyLimit(daily);
        return g;
    }

    // ---------- decide ----------

    @Test
    void decideAllowsByDefaultWithoutGrant() {
        when(grantMapper.selectOne(any())).thenReturn(null);
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R0), "{}");
        assertTrue(d.allowed());
        assertFalse(d.needsConfirm());
        assertNull(d.reason());
    }

    @Test
    void decideR3ForcesHumanConfirmEvenWithPermissiveGrant() {
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R3), "{}");
        assertTrue(d.allowed());
        assertTrue(d.needsConfirm(), "R3 必须人工确认");
        assertTrue(d.reason().contains("强制人工确认"));
    }

    @Test
    void decideDeniedWhenGrantDisablesTool() {
        when(grantMapper.selectOne(any())).thenReturn(grant(0, 0, null, null));
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R2), "{}");
        assertFalse(d.allowed());
        assertTrue(d.reason().contains("禁用"));
    }

    @Test
    void decideDeniedWhenDailyLimitReached() {
        when(grantMapper.selectOne(any())).thenReturn(grant(1, 0, null, 2));
        when(actionMapper.selectCount(any())).thenReturn(2L);
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R2), "{}");
        assertFalse(d.allowed());
        assertTrue(d.reason().contains("每日调用上限"));
    }

    @Test
    void decideDeniedWhenAmountExceedsCap() {
        when(grantMapper.selectOne(any())).thenReturn(grant(1, 0, new BigDecimal("100"), null));
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R2), "{\"qty\":10,\"price\":20}");
        assertFalse(d.allowed());
        assertTrue(d.reason().contains("超过授权上限"), d.reason());
    }

    @Test
    void decideAllowsWhenAmountWithinCap() {
        when(grantMapper.selectOne(any())).thenReturn(grant(1, 0, new BigDecimal("100"), null));
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R2), "{\"qty\":1,\"price\":50}");
        assertTrue(d.allowed());
        assertFalse(d.needsConfirm());
    }

    @Test
    void decideNeedsConfirmWhenGrantRequires() {
        when(grantMapper.selectOne(any())).thenReturn(grant(1, 1, null, null));
        AiAgentService.Decision d = service.decide(1L, spec(ToolSpec.R2), "{}");
        assertTrue(d.allowed());
        assertTrue(d.needsConfirm());
        assertTrue(d.reason().contains("二次确认"));
    }

    @Test
    void extractAmountVariants() {
        assertEquals(0, new BigDecimal("50").compareTo(AiAgentService.extractAmount("{\"amount\":50}")));
        assertEquals(0, new BigDecimal("30.5").compareTo(AiAgentService.extractAmount("{\"totalAmount\":30.5}")));
        assertEquals(0, new BigDecimal("6").compareTo(AiAgentService.extractAmount("{\"qty\":2,\"price\":3}")));
        assertNull(AiAgentService.extractAmount("{}"));
        assertNull(AiAgentService.extractAmount("not-json"));
        assertNull(AiAgentService.extractAmount("{\"qty\":2}"));
    }

    // ---------- enqueue / confirm / reject ----------

    @Test
    void enqueueInsertsQueuedAction() {
        doAnswer(inv -> {
            ((AiAgentActionEntity) inv.getArgument(0)).setId(77L);
            return 1;
        }).when(actionMapper).insert(any(AiAgentActionEntity.class));
        Long id = service.enqueue(new ToolContext(1L, "admin", null, 5L), spec(ToolSpec.R3),
                "{\"orderId\":9}", "R3 强制确认");
        assertEquals(77L, id);
        verify(actionMapper).insert(org.mockito.ArgumentMatchers.<AiAgentActionEntity>argThat(a ->
                "queued".equals(a.getDecision()) && "t1".equals(a.getToolName()) && a.getRiskLevel() == 3));
    }

    private void login() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"))));
    }

    @Test
    void confirmExecutesQueuedActionAndAudits() {
        login();
        AiAgentActionEntity action = new AiAgentActionEntity();
        action.setId(9L);
        action.setUserId(1L);
        action.setToolName("t1");
        action.setDecision("queued");
        action.setArgsJson("{\"orderId\":9}");
        when(actionMapper.selectById(9L)).thenReturn(action);
        when(toolRegistry.spec("t1")).thenReturn(spec(ToolSpec.R3));
        when(toolRegistry.execute(eq("t1"), anyString(), any())).thenReturn(new ToolResult("{\"ok\":true}", "{}"));

        Map<String, Object> out = service.confirm(9L);
        assertEquals("executed", out.get("status"));
        assertEquals("executed", action.getDecision());
        assertEquals(1L, action.getDecidedBy());
        verify(actionMapper).updateById(action);
    }

    @Test
    void confirmRejectsNonQueuedAction() {
        AiAgentActionEntity action = new AiAgentActionEntity();
        action.setId(9L);
        action.setDecision("executed");
        when(actionMapper.selectById(9L)).thenReturn(action);
        BizException e = assertThrows(BizException.class, () -> service.confirm(9L));
        assertEquals(409, e.getCode());
    }

    @Test
    void confirmMissingActionIs404() {
        when(actionMapper.selectById(404L)).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> service.confirm(404L));
        assertEquals(404, e.getCode());
    }

    @Test
    void rejectMarksQueuedActionRejected() {
        login();
        AiAgentActionEntity action = new AiAgentActionEntity();
        action.setId(9L);
        action.setDecision("queued");
        when(actionMapper.selectById(9L)).thenReturn(action);
        service.reject(9L, "不需要");
        assertEquals("rejected", action.getDecision());
        assertEquals("不需要", action.getReason());
        assertEquals(1L, action.getDecidedBy());
        verify(actionMapper).updateById(action);
    }

    // ---------- grants ----------

    @Test
    void upsertGrantRejectsUnknownTool() {
        when(toolRegistry.spec("nope")).thenReturn(null);
        BizException e = assertThrows(BizException.class,
                () -> service.upsertGrant(1L, "nope", true, false, null, null));
        assertEquals(400, e.getCode());
    }

    @Test
    void upsertGrantInsertsNewGrant() {
        when(toolRegistry.spec("t1")).thenReturn(spec(ToolSpec.R2));
        final AiAgentGrantEntity[] inserted = new AiAgentGrantEntity[1];
        when(grantMapper.selectOne(any())).thenAnswer(inv -> inserted[0]);
        doAnswer(inv -> {
            AiAgentGrantEntity g = inv.getArgument(0);
            g.setId(3L);
            inserted[0] = g;
            return 1;
        }).when(grantMapper).insert(any(AiAgentGrantEntity.class));
        when(toolRegistry.names()).thenReturn(java.util.Set.of("t1"));
        when(actionMapper.selectCount(any())).thenReturn(0L);

        Map<String, Object> entry = service.upsertGrant(1L, "t1", false, true, new BigDecimal("500"), 10);
        assertEquals("t1", entry.get("name"));
        assertFalse((Boolean) entry.get("allowed"));
        assertTrue((Boolean) entry.get("requireConfirm"));
        verify(grantMapper).insert(org.mockito.ArgumentMatchers.<AiAgentGrantEntity>argThat(g ->
                g.getIsAllowed() == 0 && g.getRequireConfirm() == 1
                        && new BigDecimal("500").compareTo(g.getMaxAmount()) == 0 && g.getDailyLimit() == 10));
    }

    @Test
    void upsertGrantUpdatesExistingAndCanClearCaps() {
        when(toolRegistry.spec("t1")).thenReturn(spec(ToolSpec.R2));
        when(grantMapper.selectOne(any())).thenReturn(grant(1, 1, new BigDecimal("100"), 5));
        when(toolRegistry.names()).thenReturn(java.util.Set.of("t1"));
        when(actionMapper.selectCount(any())).thenReturn(0L);

        service.upsertGrant(1L, "t1", true, false, null, null);
        verify(grantMapper).update(isNull(), any());
        verify(grantMapper, org.mockito.Mockito.never()).insert(any(AiAgentGrantEntity.class));
    }
}
