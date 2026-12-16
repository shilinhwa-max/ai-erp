package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.ratelimit.RateLimiterService;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.ai.dto.AiChatReq;
import com.aierp.module.ai.entity.AiConversationEntity;
import com.aierp.module.ai.entity.AiMessageEntity;
import com.aierp.module.ai.gateway.ChatMessage;
import com.aierp.module.ai.gateway.ModelGateway;
import com.aierp.module.ai.mapper.AiConversationMapper;
import com.aierp.module.ai.mapper.AiMessageMapper;
import com.aierp.module.ai.scenario.AiScenario;
import com.aierp.module.ai.scenario.ScenarioRegistry;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 语音通道（V18 / Phase D3）：SSE 流式对话。
 * 事件：meta → delta*（token 增量）→ done(full, conversationId)；异常 → error(code,message)。
 * 与 /api/ai/chat 的差别：无工具调用（语音播报场景），普通对话直连模型流式输出；
 * 未配置 DEEPSEEK_API_KEY 时快速 error(502)，控制台 UI 显式提示。
 */
@Service
public class AiVoiceService {

    private static final Logger log = LoggerFactory.getLogger(AiVoiceService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ModelGateway modelGateway;
    private final ScenarioRegistry scenarioRegistry;
    private final AiConversationMapper conversationMapper;
    private final AiMessageMapper messageMapper;
    private final RateLimiterService rateLimiter;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "ai-voice-sse");
        t.setDaemon(true);
        return t;
    });

    public AiVoiceService(ModelGateway modelGateway, ScenarioRegistry scenarioRegistry,
                          AiConversationMapper conversationMapper, AiMessageMapper messageMapper,
                          RateLimiterService rateLimiter) {
        this.modelGateway = modelGateway;
        this.scenarioRegistry = scenarioRegistry;
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.rateLimiter = rateLimiter;
    }

    /** SSE 事件出口（便于单测注入记录型实现）。 */
    public interface EventSink {
        void meta(Map<String, Object> payload);

        void delta(String text);

        void done(String fullText, Long conversationId);

        void error(int code, String message);
    }

    public SseEmitter stream(AiChatReq req) {
        Long userId = CurrentUser.id();
        SseEmitter emitter = new SseEmitter(120_000L);
        executor.execute(() -> {
            AtomicBoolean closed = new AtomicBoolean(false);
            EventSink sink = new EventSink() {
                @Override
                public void meta(Map<String, Object> payload) {
                    send(emitter, closed, "meta", payload);
                }

                @Override
                public void delta(String text) {
                    send(emitter, closed, "delta", Map.of("text", text));
                }

                @Override
                public void done(String fullText, Long conversationId) {
                    send(emitter, closed, "done", Map.of("answer", fullText, "conversationId", conversationId));
                }

                @Override
                public void error(int code, String message) {
                    send(emitter, closed, "error", Map.of("code", code, "message", message));
                }
            };
            try {
                runVoice(req, sink, userId);
            } finally {
                emitter.complete();
            }
        });
        return emitter;
    }

    /** 核心流程（与 SSE 解耦，单测直调；同线程取当前用户）。 */
    public void runVoice(AiChatReq req, EventSink sink) {
        runVoice(req, sink, CurrentUser.id());
    }

    /** 核心流程（SSE 异步线程调用时由请求线程捕获 userId 传入）。 */
    public void runVoice(AiChatReq req, EventSink sink, Long userId) {
        if (userId == null) {
            sink.error(401, "未登录");
            return;
        }
        if (!rateLimiter.tryAcquire("ai:chat:" + userId, 20, Duration.ofMinutes(1))) {
            sink.error(429, "AI 调用过于频繁（20 次/分钟），请稍后再试");
            return;
        }
        AiScenario scenario;
        try {
            scenario = scenarioRegistry.get(req.getScenario());
        } catch (BizException e) {
            sink.error(e.getCode(), e.getMessage());
            return;
        }

        AiConversationEntity conv;
        if (req.getConversationId() != null) {
            conv = conversationMapper.selectById(req.getConversationId());
            if (conv == null || !userId.equals(conv.getUserId())) {
                sink.error(404, "会话不存在");
                return;
            }
        } else {
            conv = new AiConversationEntity();
            conv.setUserId(userId);
            conv.setScenarioCode(scenario.code());
            conv.setTitle(req.getMessage().length() > 50 ? req.getMessage().substring(0, 50) : req.getMessage());
            conv.setStartedAt(LocalDateTime.now());
            conversationMapper.insert(conv);
        }
        saveMessage(conv.getId(), "user", req.getMessage(), "success", null, 0L);

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("conversationId", conv.getId());
        meta.put("scenario", scenario.code());
        meta.put("mode", "stream");
        sink.meta(meta);

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.builder().role("system").content(
                "你是 AI-ERP 的语音助手，当前场景：" + scenario.name() + "（" + scenario.code() + "）。\n"
                        + "回答要求：口语化、简洁（尽量 3 句以内），直接给结论与下一步动作；"
                        + "不要输出 Markdown 符号、代码块或 JSON（内容将经 TTS 播报）。"
                        + "不要编造数据；不确定时明确说明并建议在控制台查看明细。").build());
        for (AiMessageEntity m : recentMessages(conv.getId())) {
            if ("assistant".equals(m.getRole()) && m.getContent() != null) {
                messages.add(ChatMessage.builder().role("assistant").content(m.getContent()).build());
            }
        }
        messages.add(ChatMessage.builder().role("user").content(req.getMessage()).build());

        StringBuilder collected = new StringBuilder();
        long startedAt = System.currentTimeMillis();
        try {
            modelGateway.chatStream(messages, delta -> {
                collected.append(delta);
                sink.delta(delta);
            });
            saveMessage(conv.getId(), "assistant", collected.toString(), "success", null,
                    System.currentTimeMillis() - startedAt);
            sink.done(collected.toString(), conv.getId());
        } catch (IllegalStateException e) {
            log.warn("语音流式失败 conv={}: {}", conv.getId(), e.getMessage());
            saveMessage(conv.getId(), "assistant", null, "failed", e.getMessage(),
                    System.currentTimeMillis() - startedAt);
            sink.error(502, "AI 服务未配置或暂不可用：" + e.getMessage());
        } catch (Exception e) {
            log.error("语音流式异常 conv={}", conv.getId(), e);
            saveMessage(conv.getId(), "assistant", null, "failed", e.getMessage(),
                    System.currentTimeMillis() - startedAt);
            sink.error(502, "AI 服务暂时不可用");
        }
    }

    private List<AiMessageEntity> recentMessages(Long conversationId) {
        List<AiMessageEntity> list = messageMapper.selectList(new LambdaQueryWrapper<AiMessageEntity>()
                .eq(AiMessageEntity::getConversationId, conversationId)
                .eq(AiMessageEntity::getStatus, "success")
                .orderByDesc(AiMessageEntity::getId).last("LIMIT 10"));
        java.util.Collections.reverse(list);
        return list;
    }

    private void saveMessage(Long convId, String role, String content, String status, String error, Long latencyMs) {
        AiMessageEntity m = new AiMessageEntity();
        m.setConversationId(convId);
        m.setRole(role);
        m.setContent(content);
        m.setTokensIn(0);
        m.setTokensOut(0);
        m.setStatus(status);
        m.setErrorDetail(error);
        m.setLatencyMs(latencyMs);
        m.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(m);
    }

    private void send(SseEmitter emitter, AtomicBoolean closed, String name, Object payload) {
        if (closed.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().name(name).data(MAPPER.writeValueAsString(payload)));
        } catch (IOException | IllegalStateException e) {
            closed.set(true);
            log.debug("SSE 连接已断开（{}）", name);
        } catch (Exception e) {
            closed.set(true);
            log.warn("SSE 发送失败（{}）: {}", name, e.getMessage());
        }
    }
}
