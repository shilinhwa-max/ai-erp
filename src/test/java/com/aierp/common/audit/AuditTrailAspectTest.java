package com.aierp.common.audit;

import com.aierp.module.system.service.AuditService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * E05：审批与执行审计切面——成功/失败都必须留痕，失败不吞异常。
 */
class AuditTrailAspectTest {

    private AuditService auditService;
    private AuditTrailAspect aspect;
    private ProceedingJoinPoint pjp;
    private MethodSignature signature;

    @BeforeEach
    void setUp() {
        auditService = Mockito.mock(AuditService.class);
        aspect = new AuditTrailAspect(auditService);
        pjp = Mockito.mock(ProceedingJoinPoint.class);
        signature = Mockito.mock(MethodSignature.class);
        when(pjp.getSignature()).thenReturn(signature);
        when(signature.getName()).thenReturn("transition");
        when(signature.getDeclaringTypeName())
                .thenReturn("com.aierp.module.purchase.service.PurchaseService");
    }

    @Test
    void successRecordsAudit() throws Throwable {
        when(pjp.getArgs()).thenReturn(new Object[]{42L, "approved", 7L});
        when(pjp.proceed()).thenReturn(null);

        aspect.audit(pjp);

        verify(auditService).record(eq("purchase"), eq("transition"), eq("purchase"), eq(42L), any());
    }

    @Test
    void failureRecordsAuditAndRethrows() throws Throwable {
        when(pjp.getArgs()).thenReturn(new Object[]{42L, "posted", 7L});
        when(pjp.proceed()).thenThrow(new IllegalStateException("状态不允许"));

        assertThrows(IllegalStateException.class, () -> aspect.audit(pjp));

        verify(auditService).record(eq("purchase"), eq("transition_failed"), eq("purchase"), eq(42L),
                Mockito.argThat(d -> d instanceof Map
                        && String.valueOf(((Map<?, ?>) d).get("result")).equals("failed")
                        && String.valueOf(((Map<?, ?>) d).get("error")).contains("IllegalStateException")));
    }

    @Test
    void aiModuleRouting() throws Throwable {
        when(signature.getName()).thenReturn("confirmTask");
        when(signature.getDeclaringTypeName())
                .thenReturn("com.aierp.module.ai.controller.AiController");
        when(pjp.getArgs()).thenReturn(new Object[]{9L});
        when(pjp.proceed()).thenReturn(Map.of("orderId", 3L));

        Object r = aspect.audit(pjp);

        assertEquals(Map.of("orderId", 3L), r);
        verify(auditService).record(eq("ai"), eq("confirmTask"), eq("ai"), eq(9L), any());
    }

    @Test
    void createPurchaseDraftToolAudited() throws Throwable {
        when(signature.getName()).thenReturn("execute");
        when(signature.getDeclaringTypeName())
                .thenReturn("com.aierp.module.ai.tool.CreatePurchaseDraftTool");
        when(pjp.getArgs()).thenReturn(new Object[]{new Object(), new Object()});
        when(pjp.proceed()).thenReturn(null);

        aspect.audit(pjp);

        verify(auditService).record(eq("ai"), eq("execute"), eq("ai"), any(), any());
        // 非业务对象作为 targetId（args[0] 为 ToolContext 之类）时取值仍被记录
        verify(auditService, Mockito.never()).record(anyString(), contains("_failed"), anyString(), any(), any());
    }
}
