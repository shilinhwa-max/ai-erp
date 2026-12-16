package com.aierp.module.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 工具处理器：L0 返回数据+证据；L1 返回 draft 单据（永不 approved）。
 */
public interface ToolHandler {

    ToolSpec spec();

    ToolResult execute(JsonNode args, ToolContext context);
}
