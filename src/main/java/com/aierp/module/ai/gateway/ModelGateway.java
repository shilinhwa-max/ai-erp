package com.aierp.module.ai.gateway;

import java.util.List;
import java.util.function.Consumer;

/**
 * 模型网关：DeepSeek 仅是实现之一，接口兼容 OpenAI Chat Completions。
 * 失败降级/重试策略在实现层统一处理。
 */
public interface ModelGateway {

    ChatResult chat(List<ChatMessage> messages, List<ToolDef> tools);

    /**
     * 流式对话（语音通道用，无工具）：逐段回调文本增量。
     * 默认不支持；实现层未提供时抛 UnsupportedOperationException。
     */
    default void chatStream(List<ChatMessage> messages, Consumer<String> onDelta) {
        throw new UnsupportedOperationException("当前模型网关不支持流式对话");
    }
}
