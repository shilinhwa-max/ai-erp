package com.aierp.module.ai.intent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 结构化意图解析器单测（确定性规则，穷举触发/实体/缺失/置信度/兜底）。
 */
class IntentParserTest {

    private final IntentParser parser = new IntentParser();

    @Test
    void emptyText_unknown() {
        StructuredIntent r = parser.parse("");
        assertEquals("unknown", r.getIntent());
        assertEquals("low", r.getConfidence());
        assertNull(r.getSuggestedTool());
        r = parser.parse(null);
        assertEquals("unknown", r.getIntent());
    }

    @Test
    void submitPurchaseOrder_withOrderNo() {
        StructuredIntent r = parser.parse("帮我提交采购单 PO-202610");
        assertEquals("submit_purchase_order", r.getIntent());
        assertEquals("submit_purchase_order", r.getSuggestedTool());
        assertEquals("PO-202610", r.getEntities().get("orderNo"));
        assertTrue(r.getMissing().isEmpty());
    }

    @Test
    void submitPurchaseOrder_missingOrderNo() {
        StructuredIntent r = parser.parse("提交一下采购订单");
        assertEquals("submit_purchase_order", r.getIntent());
        assertEquals("orderNo", r.getMissing().get(0));
    }

    @Test
    void createPurchaseOrder_fullEntities() {
        StructuredIntent r = parser.parse("建一个采购单，物料：轴承钢，数量100个");
        assertEquals("create_purchase_order", r.getIntent());
        assertEquals("轴承钢", r.getEntities().get("material"));
        assertEquals("100", r.getEntities().get("qty"));
        assertTrue(r.getMissing().isEmpty());
        assertTrue(r.getSuggestedAction().contains("轴承钢"));
        assertTrue(r.getSuggestedAction().contains("100"));
    }

    @Test
    void createPurchaseOrder_missingEntities() {
        StructuredIntent r = parser.parse("开个采购单");
        assertEquals("create_purchase_order", r.getIntent());
        assertTrue(r.getMissing().contains("material"));
        assertTrue(r.getMissing().contains("qty"));
    }

    @Test
    void queryStock_withMaterial() {
        StructuredIntent r = parser.parse("查一下轴承钢的库存");
        assertEquals("query_stock", r.getIntent());
        assertEquals("轴承钢", r.getEntities().get("material"));
    }

    @Test
    void queryStock_withWarehouse() {
        StructuredIntent r = parser.parse("一号仓还有多少库存");
        assertEquals("query_stock", r.getIntent());
        assertEquals("一号仓", r.getEntities().get("warehouse"));
    }

    @Test
    void deliveryRisk_highConfidence() {
        StructuredIntent r = parser.parse("哪些订单交付风险大，有缺料和逾期的吗");
        assertEquals("delivery_risk", r.getIntent());
        assertEquals("explain_delivery_risk", r.getSuggestedTool());
        assertEquals("high", r.getConfidence());
    }

    @Test
    void queryReceivable_toolMapping() {
        StructuredIntent r = parser.parse("应收还有多少没回款");
        assertEquals("query_receivable", r.getIntent());
        assertEquals("list_overdue_ar", r.getSuggestedTool());
    }

    @Test
    void queryReceivable_withCustomer() {
        StructuredIntent r = parser.parse("客户示例客户欠款多少");
        assertEquals("query_receivable", r.getIntent());
        assertEquals("示例客户", r.getEntities().get("customer"));
    }

    @Test
    void slowMoving() {
        assertEquals("slow_moving", parser.parse("呆滞库存有哪些").getIntent());
        assertEquals("slow_moving", parser.parse("哪些货滞销了").getIntent());
    }

    @Test
    void replenish() {
        assertEquals("replenish", parser.parse("该补货了吧，给点采购建议").getIntent());
    }

    @Test
    void queryEvents_withDateRange() {
        StructuredIntent r = parser.parse("最近7天有什么事件流水");
        assertEquals("query_events", r.getIntent());
        assertEquals("list_events", r.getSuggestedTool());
        assertEquals("最近7天", r.getEntities().get("dateRange"));
    }

    @Test
    void queryMetrics() {
        StructuredIntent r = parser.parse("这个月 AI 用量和费用情况");
        assertEquals("query_metrics", r.getIntent());
        assertEquals("query_metrics", r.getSuggestedTool());
        assertEquals("本月", r.getEntities().get("dateRange"));
    }

    @Test
    void querySales_today() {
        StructuredIntent r = parser.parse("今天销售额多少");
        assertEquals("query_sales", r.getIntent());
        assertNotNull(r.getEntities().get("date"));
    }

    @Test
    void querySales_isoDate() {
        StructuredIntent r = parser.parse("2026-10-01 的销售情况");
        assertEquals("query_sales", r.getIntent());
        assertEquals("2026-10-01", r.getEntities().get("date"));
    }

    @Test
    void queryPurchase_beatsCreateOnTieBreak() {
        // 「采购订单到货了吗」：到货查询（2 个关键词）应胜过建单（1 个关键词）
        StructuredIntent r = parser.parse("采购订单到货了吗");
        assertEquals("query_purchase", r.getIntent());
    }

    @Test
    void queryPayable() {
        assertEquals("query_payable", parser.parse("这个月该付多少应付款").getIntent());
    }

    @Test
    void financeReport_lastMonth() {
        StructuredIntent r = parser.parse("上个月的利润表");
        assertEquals("finance_report", r.getIntent());
        assertEquals("上月", r.getEntities().get("dateRange"));
    }

    @Test
    void greetingAndHelp() {
        assertEquals("greeting", parser.parse("你好").getIntent());
        assertEquals("help", parser.parse("你能做什么").getIntent());
    }

    @Test
    void gibberish_unknown() {
        StructuredIntent r = parser.parse("balabala 无关内容 xyz");
        assertEquals("unknown", r.getIntent());
        assertEquals("low", r.getConfidence());
    }

    @Test
    void amountEntity() {
        StructuredIntent r = parser.parse("下一个采购单，金额5000元");
        assertEquals("create_purchase_order", r.getIntent());
        assertEquals("5000元", r.getEntities().get("amount"));
    }

    @Test
    void catalogCoversAllIntents() {
        var labels = IntentParser.intentLabels();
        assertEquals(IntentParser.allIntents().size(), labels.size());
        assertTrue(labels.containsKey("create_purchase_order"));
        assertTrue(labels.containsKey("unknown"));
    }
}
