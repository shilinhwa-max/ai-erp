package com.aierp.module.ai.service;

import com.aierp.module.ai.dto.AiModelSettingSaveReq;
import com.aierp.module.ai.entity.AiModelSettingEntity;
import com.aierp.module.ai.mapper.AiModelSettingMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * V27 模型设置：运行时 LLM 网关配置（服务地址 / API Key / 模型 / 计费单价）。
 *
 * 生效优先级：ai_model_setting 单行记录 > application.yml（aierp.deepseek.* / aierp.pricing.*，即 .env）。
 * API Key 不出明文（GET 掩码；保存时空值=保持原值）。
 * 拉取模型/测试连接支持传入临时覆盖值（保存前即可试用），留空则用当前生效配置。
 */
@Service
public class AiModelSettingService {

    private static final Logger log = LoggerFactory.getLogger(AiModelSettingService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AiModelSettingMapper mapper;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();

    @Value("${aierp.deepseek.api-key:}")
    private String envApiKey;
    @Value("${aierp.deepseek.base-url:https://api.deepseek.com}")
    private String envBaseUrl;
    @Value("${aierp.deepseek.model:deepseek-chat}")
    private String envModel;
    @Value("${aierp.pricing.input-cny-per-1m:2.0}")
    private double envInputPrice;
    @Value("${aierp.pricing.output-cny-per-1m:8.0}")
    private double envOutputPrice;

    public AiModelSettingService(AiModelSettingMapper mapper) {
        this.mapper = mapper;
    }

    /** 生效的网关连接配置。 */
    public record EffectiveConfig(String baseUrl, String apiKey, String model) {}

    /** 生效的计费单价（元/百万 Token）。 */
    public record EffectivePricing(double inputCnyPer1M, double outputCnyPer1M) {}

    public EffectiveConfig effective() {
        AiModelSettingEntity row = currentRow();
        if (row == null) {
            return new EffectiveConfig(normalizeBaseUrl(envBaseUrl), blankToNull(envApiKey), blankToNull(envModel));
        }
        return new EffectiveConfig(normalizeBaseUrl(row.getBaseUrl()), blankToNull(row.getApiKey()), blankToNull(row.getModel()));
    }

    public EffectivePricing pricing() {
        AiModelSettingEntity row = currentRow();
        if (row == null || row.getInputCnyPer1m() == null || row.getOutputCnyPer1m() == null) {
            return new EffectivePricing(envInputPrice, envOutputPrice);
        }
        return new EffectivePricing(row.getInputCnyPer1m().doubleValue(), row.getOutputCnyPer1m().doubleValue());
    }

    /** GET 出参：掩码 key + 来源标识。 */
    public Map<String, Object> view() {
        AiModelSettingEntity row = currentRow();
        EffectiveConfig cfg = effective();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("baseUrl", cfg.baseUrl());
        out.put("model", cfg.model());
        out.put("apiKey", row == null ? "" : mask(cfg.apiKey()));
        out.put("hasApiKey", cfg.apiKey() != null && !cfg.apiKey().isBlank());
        out.put("inputCnyPer1M", pricing().inputCnyPer1M());
        out.put("outputCnyPer1M", pricing().outputCnyPer1M());
        out.put("source", row == null ? "env" : "db");
        out.put("updatedAt", row == null ? null : String.valueOf(row.getUpdateTime()));
        out.put("note", row == null
                ? "当前使用 .env / application.yml 默认配置（DEEPSEEK_*），保存后写入数据库并优先生效"
                : "数据库配置已生效（覆盖 .env）");
        return out;
    }

    /** 保存（单行 upsert）。apiKey 空 = 保持原值不变。 */
    public Map<String, Object> save(AiModelSettingSaveReq req, Long userId) {
        String baseUrl = normalizeBaseUrl(req.getBaseUrl());
        if (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://")) {
            throw new IllegalArgumentException("服务地址必须以 http:// 或 https:// 开头");
        }
        if (req.getModel() == null || req.getModel().isBlank()) {
            throw new IllegalArgumentException("模型不能为空");
        }
        AiModelSettingEntity row = currentRow();
        boolean isNew = row == null;
        if (isNew) {
            row = new AiModelSettingEntity();
        }
        row.setBaseUrl(baseUrl);
        row.setModel(req.getModel().trim());
        if (req.getApiKey() != null && !req.getApiKey().isBlank()) {
            row.setApiKey(req.getApiKey().trim());
        } else if (isNew) {
            row.setApiKey("");
        }
        row.setInputCnyPer1m(req.getInputCnyPer1m() == null ? java.math.BigDecimal.valueOf(envInputPrice) : req.getInputCnyPer1m());
        row.setOutputCnyPer1m(req.getOutputCnyPer1m() == null ? java.math.BigDecimal.valueOf(envOutputPrice) : req.getOutputCnyPer1m());
        if (isNew) {
            mapper.insert(row);
        } else {
            mapper.updateById(row);
        }
        log.info("[model-setting] saved by user={} baseUrl={} model={} keyChanged={}",
                userId, baseUrl, row.getModel(), req.getApiKey() != null && !req.getApiKey().isBlank());
        return view();
    }

    /**
     * 拉取模型列表（OpenAI 兼容 GET {base}/models）。baseUrl/apiKey 空=用当前生效配置。
     */
    public List<String> fetchModels(String baseUrl, String apiKey) {
        EffectiveConfig cfg = effective();
        String base = blankToNull(baseUrl) != null ? normalizeBaseUrl(baseUrl) : cfg.baseUrl();
        String key = blankToNull(apiKey) != null ? apiKey.trim() : cfg.apiKey();
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("尚未配置 API Key：请先填写并保存，或在拉取时临时提供");
        }
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/models"))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + key)
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw new IllegalArgumentException("拉取模型失败：HTTP " + resp.statusCode() + " " + truncate(resp.body()));
            }
            TreeSet<String> ids = new TreeSet<>();
            JsonNode data = MAPPER.readTree(resp.body()).path("data");
            if (data.isArray()) {
                for (JsonNode n : data) {
                    String id = n.path("id").asText(null);
                    if (id != null && !id.isBlank()) {
                        ids.add(id);
                    }
                }
            }
            return new ArrayList<>(ids);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("[model-setting] fetchModels failed: {}", e.getMessage());
            throw new IllegalArgumentException("连接失败：" + rootMsg(e));
        }
    }

    /**
     * 测试连接：以最小请求（max_tokens=1）真实调用一次 chat/completions。
     * 返回 {ok, latencyMs, model, error?}；不抛业务异常，失败也走 200 + ok=false。
     */
    public Map<String, Object> testConnection(String baseUrl, String apiKey, String model) {
        EffectiveConfig cfg = effective();
        String base = blankToNull(baseUrl) != null ? normalizeBaseUrl(baseUrl) : cfg.baseUrl();
        String key = blankToNull(apiKey) != null ? apiKey.trim() : cfg.apiKey();
        String mdl = blankToNull(model) != null ? model.trim() : cfg.model();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("model", mdl);
        if (key == null || key.isBlank()) {
            out.put("ok", false);
            out.put("latencyMs", 0);
            out.put("error", "尚未配置 API Key：请先填写并保存，或在测试时临时提供");
            return out;
        }
        long t0 = System.currentTimeMillis();
        try {
            ObjectNode body = MAPPER.createObjectNode();
            body.put("model", mdl);
            body.put("stream", false);
            body.put("max_tokens", 1);
            ArrayNode msgs = body.putArray("messages");
            msgs.addObject().put("role", "user").put("content", "ping");
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(base + "/chat/completions"))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + key)
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            long latency = System.currentTimeMillis() - t0;
            out.put("latencyMs", latency);
            if (resp.statusCode() == 200) {
                String echoed = MAPPER.readTree(resp.body()).path("model").asText(mdl);
                out.put("ok", true);
                out.put("model", echoed);
                out.put("httpStatus", 200);
            } else {
                out.put("ok", false);
                out.put("httpStatus", resp.statusCode());
                out.put("error", "HTTP " + resp.statusCode() + " " + truncate(resp.body()));
            }
        } catch (Exception e) {
            out.put("ok", false);
            out.put("latencyMs", System.currentTimeMillis() - t0);
            out.put("error", "连接失败：" + rootMsg(e));
        }
        return out;
    }

    // ---------- 内部 ----------

    private AiModelSettingEntity currentRow() {
        List<AiModelSettingEntity> rows = mapper.selectList(null);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public static String mask(String key) {
        if (key == null || key.isBlank()) {
            return "";
        }
        String k = key.trim();
        if (k.length() <= 8) {
            return "********";
        }
        return k.substring(0, 3) + "****" + k.substring(k.length() - 4);
    }

    public static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null) {
            return "";
        }
        String s = baseUrl.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static String rootMsg(Exception e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
    }

    private static String truncate(String s) {
        return s == null ? "" : (s.length() > 300 ? s.substring(0, 300) : s);
    }
}
