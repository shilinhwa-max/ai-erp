package com.aierp.common.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C03 端到端授权集成测试：真实过滤链 + 方法级 @authz（流程文件 §5 步骤 2.1 / R-06）。
 *
 * 直接用 JwtUtil 签发令牌验证授权矩阵，不依赖已初始化的 admin 密码。
 * 数据库使用本机 aierp 开发库（写路径用例自带清理）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=authorization-flow-it-secret-0123456789abcdef0123"
})
class AuthorizationFlowIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtUtil jwtUtil;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private String token(List<String> roles, List<String> perms) {
        return jwtUtil.createToken(999991L, "it-authz-user", roles, perms);
    }

    private String bearer(List<String> roles, List<String> perms) {
        return "Bearer " + token(roles, perms);
    }

    // ---- 1. 认证（入口层） ----

    @Test
    void anonymousGets401() throws Exception {
        mvc.perform(get("/api/base/unit")).andExpect(status().isUnauthorized());
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
    }

    // ---- 2. 类级读权限 ----

    @Test
    void baseReadAllowsList() throws Exception {
        mvc.perform(get("/api/base/unit")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("base:read"))))
                .andExpect(status().isOk());
    }

    @Test
    void wrongModuleReadDenied() throws Exception {
        mvc.perform(get("/api/base/unit")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("sale:read"))))
                .andExpect(status().isForbidden());
    }

    // ---- 3. 方法级写权限覆盖类级读 ----

    @Test
    void readPermCannotWrite() throws Exception {
        mvc.perform(post("/api/base/unit")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("base:read")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void writePermCanCreateAndDeleteRoundtrip() throws Exception {
        String auth = bearer(List.of("OPERATOR"), List.of("base:write"));
        String suffix = String.valueOf(System.nanoTime());
        String body = "{\"code\":\"IT-PT-" + suffix + "\",\"name\":\"IT-PermTest-" + suffix + "\",\"decimals\":0,\"status\":1}";
        MvcResult created = mvc.perform(post("/api/base/unit")
                        .header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode node = MAPPER.readTree(created.getResponse().getContentAsString());
        assertTrue(node.get("code").asInt() == 0 || node.get("code").asInt() == 200,
                "创建应成功: " + node);
        long id = node.get("data").asLong();
        mvc.perform(delete("/api/base/unit/" + id).header("Authorization", auth))
                .andExpect(status().isOk());
    }

    // ---- 4. AI 与审批类 ----

    @Test
    void aiRequiresAiUse() throws Exception {
        mvc.perform(get("/api/ai/scenarios")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("base:read"))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/ai/scenarios")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("ai:use"))))
                .andExpect(status().isOk());
    }

    @Test
    void financePostRequiresApproveLevel() throws Exception {
        mvc.perform(post("/api/finance/receipt/999999999/approve")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("finance:read"))))
                .andExpect(status().isForbidden());
        MvcResult r = mvc.perform(post("/api/finance/receipt/999999999/submit")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("finance:approve"))))
                .andReturn();
        assertNotEquals(401, r.getResponse().getStatus());
        assertNotEquals(403, r.getResponse().getStatus());
    }

    // ---- 5. 通配与角色 ----

    @Test
    void adminStarPassesEverything() throws Exception {
        mvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", bearer(List.of("ADMIN"), List.of("*"))))
                .andExpect(status().isOk());
    }

    @Test
    void adminRoleWithoutPermPassesRoleChecks() throws Exception {
        mvc.perform(get("/api/system/user?page=1&size=1")
                        .header("Authorization", bearer(List.of("ADMIN"), List.of())))
                .andExpect(status().isOk());
    }

    @Test
    void operatorRoleWithoutPermFailsRoleChecks() throws Exception {
        mvc.perform(get("/api/system/user?page=1&size=1")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of())))
                .andExpect(status().isForbidden());
    }

    // ---- 6. 通配符边界 ----

    @Test
    void moduleWildcardOnlyMatchesItsModule() throws Exception {
        // sale:* 不能读采购（类级 purchase:read 拒绝）
        mvc.perform(get("/api/purchase/order")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("sale:*"))))
                .andExpect(status().isForbidden());
        // purchase:* 前缀匹配 purchase:read → 放行（GET 无副作用）
        mvc.perform(get("/api/purchase/order")
                        .header("Authorization", bearer(List.of("OPERATOR"), List.of("purchase:*"))))
                .andExpect(status().isOk());
    }
}
