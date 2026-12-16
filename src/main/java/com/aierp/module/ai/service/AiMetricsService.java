package com.aierp.module.ai.service;

import com.aierp.module.ai.entity.AiMessageEntity;
import com.aierp.module.ai.mapper.AiMessageMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * D02：模型调用延迟、Token、费用和错误指标——按天窗口聚合 ai_message。
 * 单价经 AiModelSettingService 解析：模型设置（数据库）优先，缺省回落到
 * application.yml 的 aierp.pricing.*（元/百万 Token）。
 */
@Service
public class AiMetricsService {

    private final AiMessageMapper messageMapper;
    private final AiModelSettingService settingService;

    public AiMetricsService(AiMessageMapper messageMapper, AiModelSettingService settingService) {
        this.messageMapper = messageMapper;
        this.settingService = settingService;
    }

    public Map<String, Object> metrics(int days) {
        if (days < 1 || days > 90) {
            days = 7;
        }
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        List<AiMessageEntity> rows = messageMapper.selectList(new LambdaQueryWrapper<AiMessageEntity>()
                .ge(AiMessageEntity::getCreatedAt, since));

        long chats = 0;
        long errors = 0;
        long tokensIn = 0;
        long tokensOut = 0;
        long latencySum = 0;
        long latencyCount = 0;
        long toolCalls = 0;
        for (AiMessageEntity m : rows) {
            if ("user".equals(m.getRole())) {
                chats++;
            } else if ("assistant".equals(m.getRole())) {
                if ("failed".equals(m.getStatus())) {
                    errors++;
                } else {
                    tokensIn += m.getTokensIn() == null ? 0 : m.getTokensIn();
                    tokensOut += m.getTokensOut() == null ? 0 : m.getTokensOut();
                    if (m.getLatencyMs() != null) {
                        latencySum += m.getLatencyMs();
                        latencyCount++;
                    }
                    if (m.getToolCalls() != null && !m.getToolCalls().isBlank()) {
                        toolCalls++;
                    }
                }
            }
        }
        AiModelSettingService.EffectivePricing pricingCfg = settingService.pricing();
        double inputPricePer1M = pricingCfg.inputCnyPer1M();
        double outputPricePer1M = pricingCfg.outputCnyPer1M();
        double cost = tokensIn / 1_000_000.0 * inputPricePer1M + tokensOut / 1_000_000.0 * outputPricePer1M;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("periodDays", days);
        out.put("since", since.toString());
        out.put("chats", chats);
        out.put("errors", errors);
        out.put("errorRate", chats == 0 ? 0.0 : Math.round(1000.0 * errors / chats) / 1000.0);
        out.put("toolCallMessages", toolCalls);
        out.put("tokensIn", tokensIn);
        out.put("tokensOut", tokensOut);
        out.put("avgLatencyMs", latencyCount == 0 ? 0 : latencySum / latencyCount);
        out.put("estimatedCostCny", Math.round(cost * 10000) / 10000.0);
        Map<String, Object> pricing = new LinkedHashMap<>();
        pricing.put("inputCnyPer1M", inputPricePer1M);
        pricing.put("outputCnyPer1M", outputPricePer1M);
        pricing.put("note", "单价由模型设置（数据库）或 aierp.pricing.* 解析（元/百万 Token）估算，实际以服务商账单为准");
        out.put("pricing", pricing);
        return out;
    }
}
