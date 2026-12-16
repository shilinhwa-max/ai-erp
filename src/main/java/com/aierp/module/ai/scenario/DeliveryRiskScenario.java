package com.aierp.module.ai.scenario;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * delivery_risk（制造/批发）："哪些订单可能延期？"
 * 工具链：query_metrics → explain_delivery_risk → create_purchase_draft
 */
@Component
public class DeliveryRiskScenario implements AiScenario {

    @Override
    public String code() {
        return "delivery_risk";
    }

    @Override
    public String name() {
        return "交付风险";
    }

    @Override
    public String systemHint() {
        return """
                你是交付风险分析助手。回答"哪些订单可能延期/有交付风险"类问题时：
                1. 先调用 explain_delivery_risk 获取缺料/逾期/临期清单（规则计算，非预测）。
                2. 如需补充订单金额/未清量，用 query_metrics（source=sales, metric=unsettled_qty）。
                3. 对缺料物料，可建议 create_purchase_draft 生成采购草稿（必须让用户确认关键参数）。
                4. 结论必须区分：事实（表格数据）与推断（你的解释）；涉及预测标注 confidence=medium。
                """;
    }

    @Override
    public List<String> allowedTools() {
        return List.of("query_metrics", "explain_delivery_risk", "create_purchase_draft");
    }
}
