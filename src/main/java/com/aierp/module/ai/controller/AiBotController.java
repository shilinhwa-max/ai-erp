package com.aierp.module.ai.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.ai.entity.AiBotEntity;
import com.aierp.module.ai.entity.AiBotExecutionEntity;
import com.aierp.module.ai.service.AiBotService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "数字员工")
@RestController
@RequestMapping("/api/ai/bot")
@RequiredArgsConstructor
public class AiBotController {

    private final AiBotService botService;

    @GetMapping
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<AiBotEntity>> list() {
        return ApiResponse.ok(botService.list());
    }

    @GetMapping("/{id}")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<AiBotEntity> get(@PathVariable Long id) {
        return ApiResponse.ok(botService.get(id));
    }

    @PostMapping
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<AiBotEntity> create(@RequestBody AiBotEntity e) {
        return ApiResponse.ok(botService.create(e));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> update(@PathVariable Long id, @RequestBody AiBotEntity e) {
        botService.update(id, e);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        botService.delete(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/execute")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<AiBotExecutionEntity> execute(@PathVariable Long id) {
        return ApiResponse.ok(botService.execute(id));
    }

    @GetMapping("/{id}/executions")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<AiBotExecutionEntity>> executions(@PathVariable Long id) {
        return ApiResponse.ok(botService.executions(id));
    }
}
