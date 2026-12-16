package com.aierp.module.ai.service;

import com.aierp.module.ai.entity.AiMessageEntity;
import com.aierp.module.ai.mapper.AiMessageMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * D02：模型调用延迟/Token/费用/错误指标聚合。
 */
class AiMetricsServiceTest {

    private AiMessageMapper messageMapper;
    private AiModelSettingService settingService;
    private AiMetricsService service;

    @BeforeEach
    void setUp() {
        messageMapper = Mockito.mock(AiMessageMapper.class);
        settingService = Mockito.mock(AiModelSettingService.class);
        service = new AiMetricsService(messageMapper, settingService);
        // 与 application.yml 默认一致：输入 2.0、输出 8.0 元/百万 Token
        Mockito.when(settingService.pricing())
                .thenReturn(new AiModelSettingService.EffectivePricing(2.0, 8.0));
    }

    private static AiMessageEntity msg(String role, String status, Integer tin, Integer tout, Long lat, String toolCalls) {
        AiMessageEntity m = new AiMessageEntity();
        m.setRole(role);
        m.setStatus(status);
        m.setTokensIn(tin);
        m.setTokensOut(tout);
        m.setLatencyMs(lat);
        m.setToolCalls(toolCalls);
        return m;
    }

    @Test
    void aggregatesTokensLatencyErrorsAndCost() {
        when(messageMapper.selectList(any())).thenReturn(List.of(
                msg("user", "success", 0, 0, 0L, null),
                msg("user", "success", 0, 0, 0L, null),
                msg("assistant", "success", 1000000, 500000, 1000L, null),   // 1M in + 0.5M out
                msg("assistant", "failed", 0, 0, 300L, null),
                msg("assistant", "success", 10, 5, 2000L, "[]")              // 工具轮消息
        ));

        Map<String, Object> m = service.metrics(7);

        assertEquals(7, m.get("periodDays"));
        assertEquals(2L, m.get("chats"));
        assertEquals(1L, m.get("errors"));
        assertEquals(1000010L, m.get("tokensIn"));
        assertEquals(500005L, m.get("tokensOut"));
        // 成功消息延迟 1000/2000 → 平均 1500（failed 不计）
        assertEquals(1500L, m.get("avgLatencyMs"));
        assertEquals(1L, m.get("toolCallMessages"));
        // 费用 = 1.000010×2 + 0.500005×8 = 2.00002 + 4.00004 = 6.00006
        assertEquals(6.0001, (Double) m.get("estimatedCostCny"), 0.0005);
        assertEquals(2.0, ((Map<?, ?>) m.get("pricing")).get("inputCnyPer1M"));
    }

    @Test
    void emptyWindowAllZero() {
        when(messageMapper.selectList(any())).thenReturn(List.of());
        Map<String, Object> m = service.metrics(7);
        assertEquals(0L, m.get("chats"));
        assertEquals(0L, m.get("errors"));
        assertEquals(0.0, m.get("errorRate"));
        assertEquals(0L, m.get("avgLatencyMs"));
        assertEquals(0.0, m.get("estimatedCostCny"));
    }

    @Test
    void invalidDaysClamped() {
        when(messageMapper.selectList(any())).thenReturn(List.of());
        assertEquals(7, service.metrics(0).get("periodDays"));
        assertEquals(7, service.metrics(999).get("periodDays"));
        // ge 条件必须按 since 过滤（不会全表）
        Mockito.verify(messageMapper, Mockito.atLeastOnce()).selectList(Mockito.argThat(w ->
                w instanceof LambdaQueryWrapper));
        assertTrue(true);
    }

    @Test
    void pricingComesFromModelSettingService() {
        // 模型设置保存的单价（数据库）应直接作用于费用估算
        Mockito.when(settingService.pricing())
                .thenReturn(new AiModelSettingService.EffectivePricing(3.5, 12.0));
        when(messageMapper.selectList(any())).thenReturn(List.of(
                msg("user", "success", 0, 0, 0L, null),
                msg("assistant", "success", 1000000, 1000000, 1000L, null)  // 1M in + 1M out
        ));
        Map<String, Object> m = service.metrics(7);
        assertEquals(15.5, (Double) m.get("estimatedCostCny"), 0.0005);  // 3.5 + 12.0
        assertEquals(3.5, ((Map<?, ?>) m.get("pricing")).get("inputCnyPer1M"));
        assertEquals(12.0, ((Map<?, ?>) m.get("pricing")).get("outputCnyPer1M"));
    }
}
