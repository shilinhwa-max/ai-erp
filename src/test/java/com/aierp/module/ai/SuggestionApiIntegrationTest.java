package com.aierp.module.ai;

import com.aierp.common.security.AuthUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.ai.mapper.AiSuggestionMapper;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.mapper.InvStockMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * V18 阶段 D1 验收：建议引擎端到端（真实 MySQL aierp_dsl_it + V18 迁移）——
 * 播种低库存 → /scan 生成 stock_alert + slow_moving → 同日重扫全跳过 →
 * 列表/计数/已读/忽略状态流转 → 不存在建议 404。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=suggestion-api-secret-0123456789abcdef012345"
})
@Transactional
class SuggestionApiIntegrationTest {

    private static final ObjectMapper M = new ObjectMapper();

    @Autowired MockMvc mockMvc;
    @Autowired MaterialMapper materialMapper;
    @Autowired InvStockMapper stockMapper;
    @Autowired AiSuggestionMapper suggestionMapper;
    @Autowired JwtUtil jwtUtil;

    private String token;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
        token = jwtUtil.createToken(1L, "admin", List.of("ADMIN"), List.of("*"));

        // 去重键为 type:日期，若库里残留当天建议会让首个扫描的 skipped 不为 0；
        // 先清空（本测试 @Transactional，结束后回滚，不影响真实数据）
        suggestionMapper.delete(new LambdaQueryWrapper<>());

        MaterialEntity m = new MaterialEntity();
        m.setCode("SG-M1");
        m.setName("建议引擎验收物料");
        m.setCostPrice(new BigDecimal("6"));
        m.setSafetyStock(new BigDecimal("10"));
        m.setStatus(1);
        materialMapper.insert(m);

        InvStockEntity s = new InvStockEntity();
        s.setWarehouseId(1L);
        s.setMaterialId(m.getId());
        s.setQty(new BigDecimal("2"));
        s.setAvgCost(new BigDecimal("6"));
        s.setUpdateTime(LocalDateTime.now());
        stockMapper.insert(s);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private JsonNode postJson(String url, String bearer) throws Exception {
        var req = post(url);
        if (bearer != null) {
            req.header("Authorization", "Bearer " + bearer);
        }
        MvcResult res = mockMvc.perform(req).andExpect(status().isOk()).andReturn();
        return M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void scanGeneratesThenDeduplicatesAndTransitions() throws Exception {
        JsonNode scan1 = postJson("/api/ai/suggestions/scan", token).path("data");
        assertEquals(1, scan1.path("byType").path("stock_alert").asInt(), "应生成 1 条安全库存建议");
        assertEquals(1, scan1.path("byType").path("slow_moving").asInt(), "应生成 1 条呆滞库存建议");
        int types = 0;
        int generated = 0;
        for (JsonNode v : scan1.path("byType")) {
            types++;
            generated += v.asInt();
        }
        assertEquals(generated, scan1.path("generated").asInt(), "generated 应等于各类型之和");
        assertEquals(0, scan1.path("skipped").asInt());

        JsonNode scan2 = postJson("/api/ai/suggestions/scan", token).path("data");
        assertEquals(0, scan2.path("generated").asInt(), "同日重扫应全部去重跳过");
        assertEquals(types, scan2.path("skipped").asInt());

        MvcResult listRes = mockMvc.perform(get("/api/ai/suggestions")
                        .param("type", "stock_alert")
                        .param("size", "20")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode list = M.readTree(listRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        JsonNode records = list.path("records");
        assertTrue(records.size() >= 1);
        long id = records.get(0).path("id").asLong();
        assertTrue(records.get(0).path("title").asText().contains("安全库存"));
        assertEquals("new", records.get(0).path("status").asText());

        JsonNode read = postJson("/api/ai/suggestions/" + id + "/read", token).path("data");
        assertEquals("read", read.path("status").asText());

        MvcResult countsRes = mockMvc.perform(get("/api/ai/suggestions/counts")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode counts = M.readTree(countsRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertTrue(counts.path("total").asLong() >= 2);
        assertTrue(counts.path("new").asLong() >= 1);

        JsonNode dismissed = postJson("/api/ai/suggestions/" + id + "/dismiss", token).path("data");
        assertEquals("dismissed", dismissed.path("status").asText());
    }

    @Test
    void unknownSuggestionReadReturns404() throws Exception {
        JsonNode body = postJson("/api/ai/suggestions/99999999/read", token);
        assertEquals(404, body.path("code").asInt());
    }
}
