package com.aierp.module.ai.tool;

import com.aierp.module.event.entity.BizEventEntity;
import com.aierp.module.event.mapper.BizEventMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * list_events（R0 只读）：查事件流（module + afterTime）。
 */
@Component
public class ListEventsTool implements ToolHandler {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final BizEventMapper eventMapper;

    public ListEventsTool(BizEventMapper eventMapper) {
        this.eventMapper = eventMapper;
    }

    @Override
    public ToolSpec spec() {
        return ToolSpec.readOnly("list_events",
                "查询业务事件流。module: purchase/sales/inventory/finance/system；afterTime 为 ISO8601 起始时间。",
                ToolSpec.R0,
                """
                {
                  "type": "object",
                  "properties": {
                    "module": {"type": "string"},
                    "afterTime": {"type": "string", "description": "ISO8601 如 2026-10-01T00:00:00"}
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
                java.util.List.of("event:read"));
    }

    @Override
    public ToolResult execute(JsonNode args, ToolContext context) {
        String module = args.path("module").asText(null);
        String afterTime = args.path("afterTime").asText(null);
        LocalDateTime after = afterTime == null || afterTime.isBlank() ? null : LocalDateTime.parse(afterTime);
        List<BizEventEntity> events = eventMapper.selectList(new LambdaQueryWrapper<BizEventEntity>()
                .eq(module != null && !module.isBlank(), BizEventEntity::getModule, module)
                .gt(after != null, BizEventEntity::getOccurredAt, after)
                .orderByDesc(BizEventEntity::getId)
                .last("LIMIT 200"));
        try {
            ObjectNode evidence = MAPPER.createObjectNode();
            evidence.put("calc", "events module=" + module + " afterTime=" + afterTime + " limit=200");
            evidence.put("confidence", "high");
            evidence.putArray("sources").addObject()
                    .put("table", "biz_event").put("rows", events.size())
                    .put("asOf", LocalDateTime.now().toString());
            return new ToolResult(MAPPER.writeValueAsString(events), evidence.toString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
