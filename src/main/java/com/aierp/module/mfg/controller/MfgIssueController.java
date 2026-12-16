package com.aierp.module.mfg.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.mfg.dto.MfgIssueSaveReq;
import com.aierp.module.mfg.entity.MfgIssueEntity;
import com.aierp.module.mfg.entity.MfgIssueItemEntity;
import com.aierp.module.mfg.service.MfgIssueService;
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

import java.util.List;
import java.util.Map;

@Tag(name = "生产-领料退料")
@RestController
@RequestMapping("/api/mfg/issue")
@PreAuthorize("@authz.check('mfg:read')")
public class MfgIssueController {

    private final MfgIssueService issueService;

    public MfgIssueController(MfgIssueService issueService) {
        this.issueService = issueService;
    }

    @GetMapping
    public ApiResponse<Page<MfgIssueEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "20") long size,
                                                  @RequestParam(required = false) String issueType,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) Long orderId) {
        return ApiResponse.ok(issueService.page(page, size, issueType, status, orderId));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        MfgIssueEntity issue = issueService.require(id);
        List<MfgIssueItemEntity> items = issueService.items(id);
        return ApiResponse.ok(Map.of("issue", issue, "items", items));
    }

    @PostMapping
    @Idempotent(operation = "mfg.issue.create")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Long> create(@Valid @RequestBody MfgIssueSaveReq req) {
        return ApiResponse.ok(issueService.create(req));
    }

    @PostMapping("/{id}/post")
    @Idempotent(operation = "mfg.issue.post")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        issueService.post(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        issueService.delete(id);
        return ApiResponse.ok();
    }
}
