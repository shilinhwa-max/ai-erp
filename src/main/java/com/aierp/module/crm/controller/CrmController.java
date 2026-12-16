package com.aierp.module.crm.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.module.crm.dto.ContractSaveReq;
import com.aierp.module.crm.dto.FollowSaveReq;
import com.aierp.module.crm.dto.OpportunitySaveReq;
import com.aierp.module.crm.entity.CrmContractEntity;
import com.aierp.module.crm.entity.CrmFollowEntity;
import com.aierp.module.crm.entity.CrmOpportunityEntity;
import com.aierp.module.crm.service.CrmContractService;
import com.aierp.module.crm.service.CrmFollowService;
import com.aierp.module.crm.service.CrmOpportunityService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "客户协同 CRM")
@RestController
@RequestMapping("/api/crm")
@PreAuthorize("@authz.check('crm:read')")
public class CrmController {

    private final CrmOpportunityService opportunityService;
    private final CrmFollowService followService;
    private final CrmContractService contractService;

    public CrmController(CrmOpportunityService opportunityService, CrmFollowService followService,
                         CrmContractService contractService) {
        this.opportunityService = opportunityService;
        this.followService = followService;
        this.contractService = contractService;
    }

    /* ---------------- 商机 ---------------- */

    @GetMapping("/opportunity")
    public ApiResponse<Page<CrmOpportunityEntity>> opportunities(@RequestParam(defaultValue = "1") long page,
                                                                 @RequestParam(defaultValue = "20") long size,
                                                                 @RequestParam(required = false) String stage,
                                                                 @RequestParam(required = false) Long customerId) {
        return ApiResponse.ok(opportunityService.page(page, size, stage, customerId));
    }

    @GetMapping("/opportunity/{id}")
    public ApiResponse<CrmOpportunityEntity> opportunity(@PathVariable Long id) {
        return ApiResponse.ok(opportunityService.require(id));
    }

    @PostMapping("/opportunity")
    @Idempotent(operation = "crm.opportunity.create")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Long> createOpportunity(@Valid @RequestBody OpportunitySaveReq req) {
        return ApiResponse.ok(opportunityService.create(req));
    }

    @PutMapping("/opportunity/{id}")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Void> updateOpportunity(@PathVariable Long id,
                                               @Valid @RequestBody OpportunitySaveReq req) {
        opportunityService.update(id, req);
        return ApiResponse.ok();
    }

    @PostMapping("/opportunity/{id}/stage")
    @PreAuthorize("@authz.check('crm:approve')")
    public ApiResponse<Void> changeStage(@PathVariable Long id, @RequestParam String stage) {
        opportunityService.changeStage(id, stage);
        return ApiResponse.ok();
    }

    @DeleteMapping("/opportunity/{id}")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Void> deleteOpportunity(@PathVariable Long id) {
        opportunityService.delete(id);
        return ApiResponse.ok();
    }

    /** 销售漏斗 */
    @GetMapping("/funnel")
    public ApiResponse<Map<String, Object>> funnel() {
        return ApiResponse.ok(opportunityService.funnel());
    }

    /* ---------------- 跟进 ---------------- */

    @GetMapping("/follow")
    public ApiResponse<Page<CrmFollowEntity>> follows(@RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "20") long size,
                                                      @RequestParam(required = false) Long customerId,
                                                      @RequestParam(required = false) Long oppId) {
        return ApiResponse.ok(followService.page(page, size, customerId, oppId));
    }

    @PostMapping("/follow")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Long> createFollow(@Valid @RequestBody FollowSaveReq req) {
        return ApiResponse.ok(followService.create(req));
    }

    @DeleteMapping("/follow/{id}")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Void> deleteFollow(@PathVariable Long id) {
        followService.delete(id);
        return ApiResponse.ok();
    }

    /* ---------------- 合同 ---------------- */

    @GetMapping("/contract")
    public ApiResponse<Page<CrmContractEntity>> contracts(@RequestParam(defaultValue = "1") long page,
                                                          @RequestParam(defaultValue = "20") long size,
                                                          @RequestParam(required = false) String status,
                                                          @RequestParam(required = false) Long customerId) {
        return ApiResponse.ok(contractService.page(page, size, status, customerId));
    }

    @GetMapping("/contract/{id}")
    public ApiResponse<CrmContractEntity> contract(@PathVariable Long id) {
        return ApiResponse.ok(contractService.require(id));
    }

    @PostMapping("/contract")
    @Idempotent(operation = "crm.contract.create")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Long> createContract(@Valid @RequestBody ContractSaveReq req) {
        return ApiResponse.ok(contractService.create(req));
    }

    @PutMapping("/contract/{id}")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Void> updateContract(@PathVariable Long id, @Valid @RequestBody ContractSaveReq req) {
        contractService.update(id, req);
        return ApiResponse.ok();
    }

    @PostMapping("/contract/{id}/activate")
    @PreAuthorize("@authz.check('crm:approve')")
    public ApiResponse<Void> activate(@PathVariable Long id) {
        contractService.activate(id);
        return ApiResponse.ok();
    }

    @PostMapping("/contract/{id}/close")
    @PreAuthorize("@authz.check('crm:approve')")
    public ApiResponse<Void> close(@PathVariable Long id,
                                   @RequestParam(defaultValue = "false") boolean terminate) {
        contractService.close(id, terminate);
        return ApiResponse.ok();
    }

    @DeleteMapping("/contract/{id}")
    @PreAuthorize("@authz.check('crm:write')")
    public ApiResponse<Void> deleteContract(@PathVariable Long id) {
        contractService.delete(id);
        return ApiResponse.ok();
    }
}
