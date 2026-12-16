package com.aierp.module.ai.scenario;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ar_overdue（贸易）："哪些客户超期了？"
 * 工具链：query_metrics（应收 P4 后接入，当前先答销售额维度）+ list_events
 */
@Component
public class ArOverdueScenario implements AiScenario {

    @Override
    public String code() {
        return "ar_overdue";
    }

    @Override
    public String name() {
        return "应收超期";
    }

    @Override
    public String systemHint() {
        return """
                你是应收风险助手。回答"哪些客户超期/欠款多"类问题时：
                1. 用 list_overdue_ar 获取超期未结清应收清单（真实数据，账期=客户 credit_days）。
                2. 可用 query_metrics（source=delivery, metrics=sales_amount, dims=customer）补充发货金额排行。
                3. 超期天数=今天-due_date；金额事实来自 fin_receivable 表，必须标注 confidence=high。
                """;
    }

    @Override
    public List<String> allowedTools() {
        return List.of("list_overdue_ar", "query_metrics", "list_events");
    }
}
