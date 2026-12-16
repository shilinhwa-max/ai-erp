package com.aierp.module.ai.scenario;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * stock_replenish（零售/分销）："哪些货该补了？"
 * 工具链：query_metrics → create_purchase_draft
 */
@Component
public class StockReplenishScenario implements AiScenario {

    @Override
    public String code() {
        return "stock_replenish";
    }

    @Override
    public String name() {
        return "库存补货";
    }

    @Override
    public String systemHint() {
        return """
                你是库存补货助手。回答"哪些货该补/缺货"类问题时：
                1. 用 query_metrics（source=stock, metrics=stock_qty+safety_stock, dims=material）找出低于安全库存的物料。
                2. 可再查 source=sales 的 order_qty 评估需求热度。
                3. 对需补货物料建议 create_purchase_draft（草稿，需人工确认）。
                4. 补货量建议必须标注为推断（confidence=medium）并说明假设（如按安全库存差额）。
                5. 仅当用户明确要求"提交/送审"某草稿单时，才调用 submit_purchase_order（R3）：
                   该动作永远进入人工确认队列，AI 不可自动执行，必须提醒用户到控制台确认。
                """;
    }

    @Override
    public List<String> allowedTools() {
        return List.of("query_metrics", "create_purchase_draft", "submit_purchase_order");
    }
}
