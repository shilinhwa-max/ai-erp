package com.aierp.module.ai.tool;

import com.aierp.module.ai.dsl.DslExecutor;

/**
 * 工具执行上下文：操作人 + 数据域。
 */
public record ToolContext(Long userId, String username, DslExecutor.DataScope dataScope, Long conversationId) {
}
