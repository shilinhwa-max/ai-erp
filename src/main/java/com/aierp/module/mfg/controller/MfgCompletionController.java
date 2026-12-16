package com.aierp.module.mfg.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.mfg.dto.MfgCompletionSaveReq;
import com.aierp.module.mfg.entity.MfgCompletionEntity;
import com.aierp.module.mfg.service.MfgCompletionService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "生产-完工入库")
@RestController
@RequestMapping("/api/mfg/completion")
@PreAuthorize("@authz.check('mfg:read')")
public class MfgCompletionController {

    private final MfgCompletionService completionService;

    public MfgCompletionController(MfgCompletionService completionService) {
        this.completionService = completionService;
    }

    @GetMapping
    public ApiResponse<Page<MfgCompletionEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "20") long size,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) Long orderId) {
        return ApiResponse.ok(completionService.page(page, size, status, orderId));
    }

    @GetMapping("/{id}")
    public ApiResponse<MfgCompletionEntity> detail(@PathVariable Long id) {
        return ApiResponse.ok(completionService.require(id));
    }

    @PostMapping
    @Idempotent(operation = "mfg.completion.create")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Long> create(@Valid @RequestBody MfgCompletionSaveReq req) {
        return ApiResponse.ok(completionService.create(req));
    }

    @PostMapping("/{id}/post")
    @Idempotent(operation = "mfg.completion.post")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        completionService.post(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        completionService.delete(id);
        return ApiResponse.ok();
    }
}
