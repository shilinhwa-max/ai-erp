package com.aierp.module.ai.tool;

import com.aierp.module.finance.entity.FinReceivableEntity;
import com.aierp.module.finance.service.FinanceService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * list_overdue_ar（R0 只读）：超期应收清单（due_date < today 且未结清）。
 */
@Component
public class ListOverdueArTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final FinanceService financeService;

    public ListOverdueArTool(FinanceService financeService) {
        this.financeService = financeService;
    }

    @Override
    public ToolSpec spec() {
        return ToolSpec.readOnly("list_overdue_ar",
                "查询超期未结清的应收单（到期日早于今天）。customerId 可选。",
                ToolSpec.R0,
                """
                {
                  "type": "object",
                  "properties": {
                    "customerId": {"type": "integer"}
                  }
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
                java.util.List.of("finance:read"));
    }

    @Override
    public ToolResult execute(JsonNode args, ToolContext context) {
        Long customerId = args.path("customerId").isMissingNode() || args.path("customerId").isNull()
                ? null : args.path("customerId").asLong();
        List<FinReceivableEntity> list = financeService.overdueReceivables(customerId);
        try {
            ObjectNode evidence = MAPPER.createObjectNode();
            evidence.put("calc", "超期=due_date<today 且 status in (open,partial)；账期=客户credit_days");
            evidence.put("confidence", "high");
            evidence.putArray("sources").addObject()
                    .put("table", "fin_receivable").put("rows", list.size())
                    .put("asOf", LocalDateTime.now().toString());
            return new ToolResult(MAPPER.writeValueAsString(list), evidence.toString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
