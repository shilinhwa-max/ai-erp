package com.aierp.module.ai.tool;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.dsl.DslExecutor;
import com.aierp.module.ai.dsl.DslValidator;
import com.aierp.module.ai.dsl.QueryPlan;
import com.aierp.module.ai.dsl.QueryResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

/**
 * query_metrics（R0 只读查询）：执行查询计划 DSL，返回数据+证据。
 */
@Component
public class QueryMetricsTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final DslValidator validator;
    private final DslExecutor executor;

    public QueryMetricsTool(DslValidator validator, DslExecutor executor) {
        this.validator = validator;
        this.executor = executor;
    }

    @Override
    public ToolSpec spec() {
        return ToolSpec.readOnly("query_metrics",
                "按查询计划 DSL 执行只读指标查询。source: purchase/sales/delivery/stock。"
                        + "指标白名单: order_amount,order_qty,unsettled_qty,stock_qty,safety_stock,sales_amount,cost_amount,gross_profit。"
                        + "维度白名单: customer,supplier,material,warehouse,category,month,status。",
                ToolSpec.R0,
                """
                {
                  "type": "object",
                  "properties": {
                    "dsl": {"type": "string", "description": "查询计划 DSL 的 JSON 字符串"}
                  },
                  "required": ["dsl"]
                }
                """,
                """
                {
                  "type": "object",
                  "properties": {
                    "calc": {"type": "string"},
                    "confidence": {"type": "string"},
                    "sources": {"type": "array"}
                  },
                  "required": ["calc", "confidence", "sources"]
                }
                """,
                java.util.List.of("report:read"));
    }

    @Override
    public ToolResult execute(JsonNode args, ToolContext context) {
        String dsl = args.path("dsl").asText(null);
        if (dsl == null || dsl.isBlank()) {
            throw new BizException(400, "dsl 参数不能为空");
        }
        QueryPlan plan = validator.validateAndParse(dsl);
        QueryResult result = executor.execute(plan, context.dataScope());
        try {
            ObjectNode evidence = MAPPER.createObjectNode();
            evidence.put("calc", result.getCalc());
            evidence.put("confidence", "high");
            var arr = evidence.putArray("sources");
            for (QueryResult.SourceRef ref : result.getSources()) {
                ObjectNode n = arr.addObject();
                n.put("table", ref.getTable());
                n.put("rows", ref.getRows());
                n.put("asOf", ref.getAsOf().toString());
            }
            return new ToolResult(MAPPER.writeValueAsString(result), evidence.toString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
