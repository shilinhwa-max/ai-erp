package com.aierp.module.ai.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.ai.entity.AiSuggestionEntity;
import com.aierp.module.ai.service.SuggestionService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 贾维斯主动建议（V18 / Phase D1）：
 * 列表/未读数/手动扫描/已读/忽略。每日 08:05 定时扫描（SuggestionScanJob）。
 */
@Tag(name = "AI 主动建议")
@RestController
@RequestMapping("/api/ai/suggestions")
@PreAuthorize("@authz.check('ai:use')")
public class AiSuggestionController {

    private final SuggestionService suggestionService;

    public AiSuggestionController(SuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    @GetMapping
    public ApiResponse<Page<AiSuggestionEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "20") long size,
                                                      @RequestParam(required = false) String status,
                                                      @RequestParam(required = false) String type) {
        return ApiResponse.ok(suggestionService.page(page, size, status, type));
    }

    @GetMapping("/counts")
    public ApiResponse<Map<String, Object>> counts() {
        return ApiResponse.ok(suggestionService.counts());
    }

    @PostMapping("/scan")
    public ApiResponse<Map<String, Object>> scan() {
        return ApiResponse.ok(suggestionService.scan());
    }

    @PostMapping("/{id}/read")
    public ApiResponse<AiSuggestionEntity> read(@PathVariable Long id) {
        return ApiResponse.ok(suggestionService.markRead(id));
    }

    @PostMapping("/{id}/dismiss")
    public ApiResponse<AiSuggestionEntity> dismiss(@PathVariable Long id) {
        return ApiResponse.ok(suggestionService.dismiss(id));
    }
}
