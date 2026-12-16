package com.aierp.module.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 工具执行结果：data 为业务数据，evidence 为证据链（L0 必填）。
 */
public record ToolResult(String dataJson, String evidenceJson) {
}
