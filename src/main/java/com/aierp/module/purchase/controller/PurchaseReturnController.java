package com.aierp.module.purchase.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.purchase.dto.PurReturnSaveReq;
import com.aierp.module.purchase.entity.PurReturnEntity;
import com.aierp.module.purchase.entity.PurReturnItemEntity;
import com.aierp.module.purchase.service.PurchaseReturnService;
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

@Tag(name = "采购退货")
@RestController
@RequestMapping("/api/purchase/return")
@PreAuthorize("@authz.check('purchase:read')")
public class PurchaseReturnController {

    private final PurchaseReturnService purchaseReturnService;

    public PurchaseReturnController(PurchaseReturnService purchaseReturnService) {
        this.purchaseReturnService = purchaseReturnService;
    }

    @GetMapping
    public ApiResponse<Page<PurReturnEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "20") long size,
                                                   @RequestParam(required = false) String status) {
        return ApiResponse.ok(purchaseReturnService.page(page, size, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        PurReturnEntity doc = purchaseReturnService.require(id);
        List<PurReturnItemEntity> items = purchaseReturnService.items(id);
        return ApiResponse.ok(Map.of("purchaseReturn", doc, "items", items));
    }

    @PostMapping
    @Idempotent(operation = "purchase.return.create")
    @PreAuthorize("@authz.check('purchase:write')")
    public ApiResponse<Long> create(@Valid @RequestBody PurReturnSaveReq req) {
        return ApiResponse.ok(purchaseReturnService.create(req));
    }

    @PostMapping("/{id}/post")
    @Idempotent(operation = "purchase.return.post")
    @PreAuthorize("@authz.check('purchase:approve')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        purchaseReturnService.post(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('purchase:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        purchaseReturnService.delete(id);
        return ApiResponse.ok();
    }
}
