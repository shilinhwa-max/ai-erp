package com.aierp.module.ai.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.ai.dto.AiModelSettingSaveReq;
import com.aierp.module.ai.service.AiModelSettingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * V27 模型设置：运行时 LLM 网关配置（system:write，仅管理员/配置角色）。
 * - GET   /api/ai/settings        查看生效配置（API Key 掩码）
 * - PUT   /api/ai/settings        保存（apiKey 空=保持原值）
 * - POST  /api/ai/settings/models 拉取模型列表（OpenAI 兼容 GET /models）
 * - POST  /api/ai/settings/test   测试连接（最小 chat 调用）
 */
@Tag(name = "模型设置")
@RestController
@RequestMapping("/api/ai/settings")
@PreAuthorize("@authz.check('system:write')")
public class AiModelSettingController {

    private final AiModelSettingService settingService;

    public AiModelSettingController(AiModelSettingService settingService) {
        this.settingService = settingService;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> view() {
        return ApiResponse.ok(settingService.view());
    }

    @PutMapping
    public ApiResponse<Map<String, Object>> save(@Valid @RequestBody AiModelSettingSaveReq req) {
        return ApiResponse.ok(settingService.save(req, CurrentUser.id()));
    }

    /** body 可选：{"baseUrl":"...","apiKey":"..."}，留空用当前生效配置。 */
    @PostMapping("/models")
    public ApiResponse<List<String>> models(@RequestBody(required = false) Map<String, String> body) {
        Map<String, String> b = body == null ? Map.of() : body;
        return ApiResponse.ok(settingService.fetchModels(b.get("baseUrl"), b.get("apiKey")));
    }

    /** body 可选：{"baseUrl":"...","apiKey":"...","model":"..."}，留空用当前生效配置。 */
    @PostMapping("/test")
    public ApiResponse<Map<String, Object>> test(@RequestBody(required = false) Map<String, String> body) {
        Map<String, String> b = body == null ? Map.of() : body;
        return ApiResponse.ok(settingService.testConnection(b.get("baseUrl"), b.get("apiKey"), b.get("model")));
    }
}
