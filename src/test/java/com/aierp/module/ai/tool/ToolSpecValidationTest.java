package com.aierp.module.ai.tool;

import com.aierp.common.security.PermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C04：ToolSpec R0–R4 风险等级与 Schema 注册校验（流程文件 §5 步骤 3.1/3.2）。
 */
class ToolSpecValidationTest {

    private static ToolSpec base(int risk, String writeMode, boolean idem, boolean approval) {
        ToolSpec s = new ToolSpec("t_" + risk, "desc", risk, "{\"type\":\"object\",\"properties\":{}}");
        s.setOutputJsonSchema("{\"type\":\"object\",\"properties\":{}}");
        s.setWriteMode(writeMode);
        s.setIdempotencySupported(idem);
        s.setRequiresHumanApproval(approval);
        s.setTimeoutMs(5000);
        return s;
    }

    @Test
    void validSpecsPass() {
        assertDoesNotThrow(() -> ToolRegistry.validate(
                base(ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, true, false)));
        assertDoesNotThrow(() -> ToolRegistry.validate(
                base(ToolSpec.R1, ToolSpec.WRITE_READ_ONLY, true, false)));
        assertDoesNotThrow(() -> ToolRegistry.validate(
                base(ToolSpec.R2, ToolSpec.WRITE_DRAFT, true, false)));
        assertDoesNotThrow(() -> ToolRegistry.validate(
                base(ToolSpec.R3, ToolSpec.WRITE_DIRECT, true, true)));
        assertDoesNotThrow(() -> ToolRegistry.validate(
                base(ToolSpec.R4, ToolSpec.WRITE_DIRECT, true, true)));
    }

    @Test
    void invalidRiskLevelRejected() {
        ToolSpec s = base(ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, true, false);
        s.setRiskLevel(5);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
        s.setRiskLevel(-1);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
    }

    @Test
    void invalidJsonSchemaRejected() {
        ToolSpec s = base(ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, true, false);
        s.setParametersJsonSchema("not json");
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
        s.setParametersJsonSchema("[1,2]");
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
    }

    @Test
    void readOnlyRiskMustBeReadOnlyMode() {
        ToolSpec s = base(ToolSpec.R0, ToolSpec.WRITE_DRAFT, true, false);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
    }

    @Test
    void writeRiskNeedsIdempotency() {
        ToolSpec s = base(ToolSpec.R2, ToolSpec.WRITE_DRAFT, false, false);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
    }

    @Test
    void highRiskNeedsApproval() {
        ToolSpec s3 = base(ToolSpec.R3, ToolSpec.WRITE_DIRECT, true, false);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s3));
        ToolSpec s4 = base(ToolSpec.R4, ToolSpec.WRITE_DIRECT, true, false);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s4));
    }

    @Test
    void timeoutMustBePositive() {
        ToolSpec s = base(ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, true, false);
        s.setTimeoutMs(0);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
    }

    @Test
    void invalidWriteModeRejected() {
        ToolSpec s = base(ToolSpec.R2, "magic", true, false);
        assertThrows(IllegalStateException.class, () -> ToolRegistry.validate(s));
    }

    @Test
    void realToolsAreAllValidAndDeclared() {
        List<ToolHandler> tools = List.of(
                stub("query_metrics", ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, List.of("report:read")),
                stub("list_events", ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, List.of("event:read")),
                stub("list_overdue_ar", ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, List.of("finance:read")),
                stub("explain_delivery_risk", ToolSpec.R1, ToolSpec.WRITE_READ_ONLY, List.of("sale:read")),
                stub("create_purchase_draft", ToolSpec.R2, ToolSpec.WRITE_DRAFT, List.of("purchase:write")),
                stub("submit_purchase_order", ToolSpec.R3, ToolSpec.WRITE_DIRECT, List.of("purchase:write")));
        ToolRegistry reg = new ToolRegistry(tools, new PermissionService());
        assertEquals(6, reg.names().size());
        ToolSpec draft = reg.spec("create_purchase_draft");
        assertTrue(draft.isIdempotencySupported());
        assertTrue(ToolSpec.WRITE_DRAFT.equals(draft.getWriteMode()));
        assertEquals(ToolSpec.R2, draft.getRiskLevel());
        ToolSpec submit = reg.spec("submit_purchase_order");
        assertEquals(ToolSpec.R3, submit.getRiskLevel());
        assertTrue(submit.isRequiresHumanApproval(), "R3 必须人工确认");
    }

    @Test
    void writeWithApprovalFactoryIsR3WithForcedApproval() {
        ToolSpec s = ToolSpec.writeWithApproval("t_approval", "desc",
                "{\"type\":\"object\",\"properties\":{}}", "{\"type\":\"object\",\"properties\":{}}",
                List.of("purchase:write"));
        assertEquals(ToolSpec.R3, s.getRiskLevel());
        assertTrue(s.isRequiresHumanApproval());
        assertTrue(s.isIdempotencySupported());
        assertEquals(ToolSpec.WRITE_DIRECT, s.getWriteMode());
        assertDoesNotThrow(() -> ToolRegistry.validate(s));
    }

    @Test
    void duplicateToolRejected() {
        List<ToolHandler> tools = List.of(stub("dup", ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, List.of()),
                stub("dup", ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, List.of()));
        assertThrows(IllegalStateException.class, () -> new ToolRegistry(tools, new PermissionService()));
    }

    @Test
    void executeEnforcesRequiredPermissions() {
        PermissionService svc = new PermissionService();
        ToolHandler h = stub("perm_tool", ToolSpec.R0, ToolSpec.WRITE_READ_ONLY, List.of("sale:read"));
        ToolRegistry reg = new ToolRegistry(List.of(h), svc);

        // 无认证 → 403
        SecurityContextHolder.clearContext();
        var ex = assertThrows(com.aierp.common.exception.BizException.class,
                () -> reg.execute("perm_tool", "{}", null));
        assertEquals(403, ex.getCode());

        // 有权限 → 通过（stub 直接返回）
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("u", "n/a",
                        List.of(new SimpleGrantedAuthority("sale:read"))));
        ToolResult r = reg.execute("perm_tool", "{}", null);
        assertEquals("{}", r.dataJson());
        SecurityContextHolder.clearContext();
    }

    private static ToolHandler stub(String name, int risk, String writeMode, List<String> perms) {
        return new ToolHandler() {
            @Override
            public ToolSpec spec() {
                ToolSpec s = new ToolSpec(name, "stub " + name, risk,
                        "{\"type\":\"object\",\"properties\":{}}");
                s.setOutputJsonSchema("{\"type\":\"object\",\"properties\":{}}");
                s.setWriteMode(writeMode);
                s.setIdempotencySupported(true);
                s.setRequiresHumanApproval(risk >= ToolSpec.R3);
                s.setRequiredPermissions(perms);
                s.setTimeoutMs(1000);
                return s;
            }

            @Override
            public ToolResult execute(com.fasterxml.jackson.databind.JsonNode args, ToolContext context) {
                return new ToolResult("{}", "{}");
            }
        };
    }
}
