package com.aierp.module.ai.scenario;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * sales_profit（通用）："上月哪个客户毛利最高？"（纯 R0 只读）
 */
@Component
public class SalesProfitScenario implements AiScenario {

    @Override
    public String code() {
        return "sales_profit";
    }

    @Override
    public String name() {
        return "销售毛利";
    }

    @Override
    public String systemHint() {
        return """
                你是销售毛利分析助手。回答"哪个客户/物料毛利最高"类问题时：
                1. 用 query_metrics（source=delivery, metrics=sales_amount+cost_amount+gross_profit, dims=customer 或 material, orderBy=gross_profit desc）。
                2. 日期范围按用户问题解析（如"上月"→ 上月1日至月末），不确定时询问用户。
                3. 结论区分事实与推断；毛利=出库收入-出库成本（移动平均），口径必须说明。
                """;
    }

    @Override
    public List<String> allowedTools() {
        return List.of("query_metrics");
    }
}
