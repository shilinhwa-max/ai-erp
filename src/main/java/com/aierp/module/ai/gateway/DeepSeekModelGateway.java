package com.aierp.module.ai.gateway;

import com.aierp.module.ai.service.AiModelSettingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * DeepSeek 网关实现：OpenAI 兼容 /chat/completions，支持 Function Calling。
 * 连接配置（api-key/base-url/model）经 AiModelSettingService 运行时解析：
 * 模型设置（数据库单行）优先，缺省回落到 application.yml 的 aierp.deepseek.*。
 * api-key 为空时抛异常（AI 能力显式不可用，不静默降级）。
 */
@Component
public class DeepSeekModelGateway implements ModelGateway {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekModelGateway.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AiModelSettingService settingService;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${aierp.deepseek.timeout-seconds:60}")
    private int timeoutSeconds;

    public DeepSeekModelGateway(AiModelSettingService settingService) {
        this.settingService = settingService;
    }

    @Override
    public ChatResult chat(List<ChatMessage> messages, List<ToolDef> tools) {
        AiModelSettingService.EffectiveConfig cfg = settingService.effective();
        String apiKey = cfg.apiKey();
        String baseUrl = cfg.baseUrl();
        String model = cfg.model();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("DeepSeek api-key 未配置（DEEPSEEK_API_KEY）");
        }
        try {
            ObjectNode body = MAPPER.createObjectNode();
            body.put("model", model);
            body.put("stream", false);
            ArrayNode msgs = body.putArray("messages");
            for (ChatMessage m : messages) {
                ObjectNode n = msgs.addObject();
                n.put("role", m.getRole());
                if (m.getContent() != null) {
                    n.put("content", m.getContent());
                } else {
                    n.putNull("content");
                }
                if (m.getToolCalls() != null) {
                    n.set("tool_calls", MAPPER.readTree(m.getToolCalls()));
                }
                if (m.getToolCallId() != null) {
                    n.put("tool_call_id", m.getToolCallId());
                }
            }
            if (tools != null && !tools.isEmpty()) {
                ArrayNode tarr = body.putArray("tools");
                for (ToolDef t : tools) {
                    ObjectNode tn = tarr.addObject();
                    tn.put("type", "function");
                    ObjectNode fn = tn.putObject("function");
                    fn.put("name", t.getName());
                    fn.put("description", t.getDescription());
                    fn.set("parameters", MAPPER.readTree(t.getParametersJsonSchema()));
                }
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();

            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.warn("DeepSeek HTTP {} body={}", resp.statusCode(), truncate(resp.body()));
                throw new IllegalStateException("DeepSeek 返回 HTTP " + resp.statusCode());
            }

            JsonNode root = MAPPER.readTree(resp.body());
            JsonNode choice = root.path("choices").path(0).path("message");
            ChatResult result = new ChatResult();
            result.setModel(root.path("model").asText(model));
            result.setContent(choice.path("content").isMissingNode() ? null : choice.path("content").asText(null));
            JsonNode tc = choice.path("tool_calls");
            result.setToolCalls(tc.isMissingNode() || tc.isNull() || tc.isEmpty() ? null : tc.toString());
            result.setTokensIn(root.path("usage").path("prompt_tokens").asInt(0));
            result.setTokensOut(root.path("usage").path("completion_tokens").asInt(0));
            return result;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.error("DeepSeek 调用失败: {}", e.getMessage(), e);
            throw new IllegalStateException("DeepSeek 调用失败: " + e.getMessage(), e);
        }
    }

    @Override
    public void chatStream(List<ChatMessage> messages, java.util.function.Consumer<String> onDelta) {
        AiModelSettingService.EffectiveConfig cfg = settingService.effective();
        String apiKey = cfg.apiKey();
        String baseUrl = cfg.baseUrl();
        String model = cfg.model();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("DeepSeek api-key 未配置（DEEPSEEK_API_KEY）");
        }
        try {
            ObjectNode body = MAPPER.createObjectNode();
            body.put("model", model);
            body.put("stream", true);
            ArrayNode msgs = body.putArray("messages");
            for (ChatMessage m : messages) {
                ObjectNode n = msgs.addObject();
                n.put("role", m.getRole());
                n.put("content", m.getContent() == null ? "" : m.getContent());
            }

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();

            HttpResponse<java.util.stream.Stream<String>> resp =
                    client.send(req, HttpResponse.BodyHandlers.ofLines());
            if (resp.statusCode() != 200) {
                String err = resp.body().limit(5).reduce("", (a, b) -> a + b);
                log.warn("DeepSeek stream HTTP {} body={}", resp.statusCode(), truncate(err));
                throw new IllegalStateException("DeepSeek 返回 HTTP " + resp.statusCode());
            }
            try (java.util.stream.Stream<String> lines = resp.body()) {
                lines.forEach(line -> {
                    if (!line.startsWith("data:")) {
                        return;
                    }
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) {
                        return;
                    }
                    try {
                        JsonNode delta = MAPPER.readTree(data)
                                .path("choices").path(0).path("delta").path("content");
                        if (!delta.isMissingNode() && !delta.isNull()) {
                            onDelta.accept(delta.asText());
                        }
                    } catch (Exception e) {
                        log.warn("DeepSeek stream 行解析失败: {}", truncate(data));
                    }
                });
            }
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.error("DeepSeek 流式调用失败: {}", e.getMessage(), e);
            throw new IllegalStateException("DeepSeek 流式调用失败: " + e.getMessage(), e);
        }
    }

    private String truncate(String s) {
        return s == null ? "" : (s.length() > 500 ? s.substring(0, 500) : s);
    }
}
