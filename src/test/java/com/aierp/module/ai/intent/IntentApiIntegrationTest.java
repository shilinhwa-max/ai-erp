package com.aierp.module.ai.intent;

import com.aierp.common.security.AuthUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.ai.dto.IntentParseReq;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P4b 结构化意图端点验收：POST /api/ai/intent/parse（ai:use 鉴权、确定性解析、实体/缺失/工具建议）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=intent-api-secret-0123456789abcdef012345"
})
class IntentApiIntegrationTest {

    private static final ObjectMapper M = new ObjectMapper();

    @Autowired MockMvc mockMvc;
    @Autowired JwtUtil jwtUtil;

    private String token;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
        token = jwtUtil.createToken(1L, "admin", List.of("ADMIN"), List.of("*"));
    }

    private JsonNode parse(String text) throws Exception {
        IntentParseReq req = new IntentParseReq();
        req.setText(text);
        MvcResult res = mockMvc.perform(post("/api/ai/intent/parse")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(M.writeValueAsString(req)))
                .andExpect(status().isOk()).andReturn();
        return M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void parseReturnsStructuredIntent() throws Exception {
        JsonNode body = parse("建采购单，物料：轴承钢，数量100个");
        assertEquals(200, body.path("code").asInt());
        JsonNode d = body.path("data");
        assertEquals("create_purchase_order", d.path("intent").asText());
        assertEquals("轴承钢", d.path("entities").path("material").asText());
        assertEquals("100", d.path("entities").path("qty").asText());
        assertTrue(d.path("missing").isEmpty());
    }

    @Test
    void parseRiskMapsTool() throws Exception {
        JsonNode d = parse("哪些订单有交付风险").path("data");
        assertEquals("delivery_risk", d.path("intent").asText());
        assertEquals("explain_delivery_risk", d.path("suggestedTool").asText());
    }

    @Test
    void parseUnknownFallback() throws Exception {
        JsonNode d = parse("balabala 无关内容").path("data");
        assertEquals("unknown", d.path("intent").asText());
        assertEquals("low", d.path("confidence").asText());
    }

    @Test
    void blankTextRejected() throws Exception {
        mockMvc.perform(post("/api/ai/intent/parse")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
