package com.aierp.module.approval.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.approval.dto.ApprovalActionReq;
import com.aierp.module.approval.dto.ProcessSaveReq;
import com.aierp.module.approval.dto.StartApprovalReq;
import com.aierp.module.approval.entity.ApprovalInstanceEntity;
import com.aierp.module.approval.entity.ApprovalProcessEntity;
import com.aierp.module.approval.entity.ApprovalStepEntity;
import com.aierp.module.approval.entity.ApprovalTaskEntity;
import com.aierp.module.approval.service.ApprovalService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "审批流")
@RestController
@RequestMapping("/api/approval")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalService approvalService;

    @PostMapping("/process")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<ApprovalProcessEntity> createProcess(@RequestBody ProcessSaveReq req) {
        return ApiResponse.ok(approvalService.createProcess(req));
    }

    @PutMapping("/process/{id}")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> updateProcess(@PathVariable Long id, @RequestBody ProcessSaveReq req) {
        approvalService.updateProcess(id, req);
        return ApiResponse.ok();
    }

    @GetMapping("/process/{id}")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<ApprovalProcessEntity> getProcess(@PathVariable Long id) {
        return ApiResponse.ok(approvalService.getProcess(id));
    }

    @GetMapping("/process/{id}/steps")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<ApprovalStepEntity>> getSteps(@PathVariable Long id) {
        return ApiResponse.ok(approvalService.steps(id));
    }

    @PostMapping("/start")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<ApprovalInstanceEntity> start(@RequestBody StartApprovalReq req) {
        return ApiResponse.ok(approvalService.start(req.processCode(), req.bizType(), req.bizId(), CurrentUser.id()));
    }

    @PostMapping("/task/{taskId}")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> action(@PathVariable Long taskId, @RequestBody ApprovalActionReq req) {
        approvalService.action(taskId, CurrentUser.id(), req.action(), req.comment(), req.transferTo());
        return ApiResponse.ok();
    }

    @GetMapping("/instance/{id}")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<ApprovalInstanceEntity> instance(@PathVariable Long id) {
        return ApiResponse.ok(approvalService.instance(id));
    }

    @GetMapping("/instance/{id}/tasks")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<ApprovalTaskEntity>> instanceTasks(@PathVariable Long id) {
        return ApiResponse.ok(approvalService.tasks(id));
    }

    /** 流程列表（审批中心首页） */
    @GetMapping("/process")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<ApprovalProcessEntity>> listProcesses() {
        return ApiResponse.ok(approvalService.listProcesses());
    }

    /** 我的待办（当前登录人） */
    @GetMapping("/tasks/mine")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<java.util.Map<String, Object>>> myTasks() {
        return ApiResponse.ok(approvalService.myPendingTasks(CurrentUser.id()));
    }

    /** 实例列表（最近 N 条） */
    @GetMapping("/instances")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<ApprovalInstanceEntity>> listInstances(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(approvalService.listInstances(limit));
    }
}
