package com.aierp.common.audit;

import com.aierp.module.system.service.AuditService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * E05：审批与执行审计切面——统一覆盖业务审批/过账与 AI 执行确认，
 * 不侵入各 Service 构造（审计失败不影响主流程，AuditService 内部已兜底）。
 *
 * 切点：
 *  - 采购/销售/财务的单据状态迁移与过账（approval & posting）
 *  - AI 草稿任务的人工确认执行（execution）
 *  - AI 草稿任务的创建（execution，来源=AI 工具）
 */
@Aspect
@Component
public class AuditTrailAspect {

    private static final Logger log = LoggerFactory.getLogger(AuditTrailAspect.class);

    private final AuditService auditService;

    public AuditTrailAspect(AuditService auditService) {
        this.auditService = auditService;
    }

    @Around("execution(* com.aierp.module.purchase.service.PurchaseService.transition(..))"
            + " || execution(* com.aierp.module.purchase.service.PurchaseService.postReceipt(..))"
            + " || execution(* com.aierp.module.sale.service.SaleService.transition(..))"
            + " || execution(* com.aierp.module.sale.service.SaleService.postDelivery(..))"
            + " || execution(* com.aierp.module.finance.service.FinanceService.transitionReceipt(..))"
            + " || execution(* com.aierp.module.finance.service.FinanceService.transitionPayment(..))"
            + " || execution(* com.aierp.module.finance.service.FinanceService.postReceipt(..))"
            + " || execution(* com.aierp.module.finance.service.FinanceService.postPayment(..))"
            + " || execution(* com.aierp.module.ai.controller.AiController.confirmTask(..))"
            + " || execution(* com.aierp.module.ai.service.AiAgentService.confirm(..))"
            + " || execution(* com.aierp.module.ai.service.AiAgentService.reject(..))"
            + " || execution(* com.aierp.module.ai.tool.CreatePurchaseDraftTool.execute(..))"
            + " || execution(* com.aierp.module.ai.tool.SubmitPurchaseOrderTool.execute(..))")
    public Object audit(ProceedingJoinPoint pjp) throws Throwable {
        String method = pjp.getSignature().getName();
        String pkg = pjp.getSignature().getDeclaringTypeName();
        String module = moduleOf(pkg);
        Object[] args = pjp.getArgs();
        Object targetId = args.length > 0 ? args[0] : null;

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("method", method);
        detail.put("args", args);
        detail.put("result", "success");

        try {
            Object result = pjp.proceed();
            auditService.record(module, method, module, targetId, detail);
            return result;
        } catch (Throwable t) {
            detail.put("result", "failed");
            detail.put("error", t.getClass().getSimpleName() + ": " + t.getMessage());
            auditService.record(module, method + "_failed", module, targetId, detail);
            log.warn("审批/执行失败审计 module={} method={} err={}", module, method, t.getMessage());
            throw t;
        }
    }

    private String moduleOf(String pkg) {
        if (pkg.contains(".purchase.")) return "purchase";
        if (pkg.contains(".sale.")) return "sale";
        if (pkg.contains(".finance.")) return "finance";
        if (pkg.contains(".ai.")) return "ai";
        return "system";
    }
}
