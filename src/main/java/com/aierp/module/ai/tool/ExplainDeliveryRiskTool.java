package com.aierp.module.ai.tool;

import com.aierp.module.ai.service.DeliveryRiskService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/**
 * explain_delivery_risk（R1 分析建议）：销售订单交付风险分析。
 * 实际计算委托 {@link DeliveryRiskService}（C05 批量查询 / C06 在途口径 / E02 确定性口径）。
 * 规则（确定性，非预测）：
 *   1) 未清量 = qty - qty_delivered（approved 订单）
 *   2) 缺料：物料现存量合计 < 未清量 → 风险=stock_shortage（在途不计入可用量）
 *   3) 逾期：expect_date < today 且未清完 → 风险=overdue
 *   4) 高风险 = 缺料 或 逾期；中风险 = 未清量>0 且 7 天内到期
 */
@Component
public class ExplainDeliveryRiskTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DeliveryRiskService riskService;

    public ExplainDeliveryRiskTool(DeliveryRiskService riskService) {
        this.riskService = riskService;
    }

    @Override
    public ToolSpec spec() {
        return ToolSpec.readOnly("explain_delivery_risk",
                "分析已审核销售订单的交付风险（缺料/逾期/临期），返回订单级风险清单与原因。"
                        + "口径：在途=approved 采购订单未入库量（不含草稿/已关闭），仅作缓解提示不计入可用量。",
                ToolSpec.R1,
                """
                {
                  "type": "object",
                  "properties": {
                    "orderId": {"type": "integer", "description": "可选，只分析该订单"}
                  }
                }
                """,
                """
                {
                  "type": "object",
                  "properties": {
                    "calc": {"type": "string"},
                    "confidence": {"type": "string"},
                    "sources": {"type": "array"},
                    "risks": {"type": "array"}
                  },
                  "required": ["calc", "confidence", "sources"]
                }
                """,
                java.util.List.of("sale:read"));
    }

    @Override
    public ToolResult execute(JsonNode args, ToolContext context) {
        Long orderId = args.path("orderId").isMissingNode() || args.path("orderId").isNull()
                ? null : args.path("orderId").asLong();
        DeliveryRiskService.Report report = riskService.analyze(orderId, context.dataScope());
        try {
            com.fasterxml.jackson.databind.node.ObjectNode evidence = MAPPER.createObjectNode();
            evidence.put("calc", report.calc());
            evidence.put("confidence", "high");
            com.fasterxml.jackson.databind.node.ObjectNode src = evidence.putArray("sources").addObject();
            src.put("table", "sal_order+sal_order_item+inv_stock+pur_order+pur_order_item");
            src.put("rows", report.data().path("riskOrders").asInt());
            src.put("asOf", java.time.LocalDateTime.now().toString());
            return new ToolResult(report.data().toString(), evidence.toString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
