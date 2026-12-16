package com.aierp.module.purchase.controller;

import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.purchase.dto.PurOrderSaveReq;
import com.aierp.module.purchase.dto.PurReceiptSaveReq;
import com.aierp.module.purchase.entity.PurOrderEntity;
import com.aierp.module.purchase.entity.PurOrderItemEntity;
import com.aierp.module.purchase.entity.PurReceiptEntity;
import com.aierp.module.purchase.entity.PurReceiptItemEntity;
import com.aierp.module.purchase.service.PurchaseService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import com.aierp.common.idempotency.Idempotent;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "采购")
@RestController
@RequestMapping("/api/purchase")
@PreAuthorize("@authz.check('purchase:read')")
public class PurchaseController {

    private final PurchaseService purchaseService;

    public PurchaseController(PurchaseService purchaseService) {
        this.purchaseService = purchaseService;
    }

    @GetMapping("/order")
    public ApiResponse<Page<PurOrderEntity>> pageOrders(@RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) Long supplierId) {
        return ApiResponse.ok(purchaseService.pageOrders(page, size, status, supplierId));
    }

    @GetMapping("/order/{id}")
    public ApiResponse<Map<String, Object>> getOrder(@PathVariable Long id) {
        PurOrderEntity order = purchaseService.getOrder(id);
        List<PurOrderItemEntity> items = purchaseService.getOrderItems(id);
        return ApiResponse.ok(Map.of("order", order, "items", items));
    }

    @PostMapping("/order")
    @Idempotent(operation = "purchase.order.create")
    @PreAuthorize("@authz.check('purchase:write')")
    public ApiResponse<Long> createOrder(@Valid @RequestBody PurOrderSaveReq req) {
        return ApiResponse.ok(purchaseService.createOrder(req));
    }

    @PostMapping("/order/{id}/submit")
    @PreAuthorize("@authz.check('purchase:write')")
    public ApiResponse<Void> submit(@PathVariable Long id) {
        purchaseService.transition(id, DocStateMachine.SUBMITTED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/order/{id}/approve")
    @PreAuthorize("@authz.check('purchase:approve')")
    public ApiResponse<Void> approve(@PathVariable Long id) {
        purchaseService.transition(id, DocStateMachine.APPROVED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/order/{id}/close")
    @PreAuthorize("@authz.check('purchase:approve')")
    public ApiResponse<Void> close(@PathVariable Long id) {
        purchaseService.transition(id, DocStateMachine.CLOSED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @GetMapping("/receipt")
    public ApiResponse<Page<PurReceiptEntity>> pageReceipts(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "20") long size,
                                                            @RequestParam(required = false) String status) {
        return ApiResponse.ok(purchaseService.pageReceipts(page, size, status));
    }

    @GetMapping("/receipt/{id}")
    public ApiResponse<Map<String, Object>> getReceipt(@PathVariable Long id) {
        PurReceiptEntity receipt = purchaseService.getReceipt(id);
        List<PurReceiptItemEntity> items = purchaseService.getReceiptItems(id);
        return ApiResponse.ok(Map.of("receipt", receipt, "items", items));
    }

    @PostMapping("/receipt")
    @Idempotent(operation = "purchase.receipt.create")
    @PreAuthorize("@authz.check('purchase:write')")
    public ApiResponse<Long> createReceipt(@Valid @RequestBody PurReceiptSaveReq req) {
        return ApiResponse.ok(purchaseService.createReceipt(req));
    }

    @PostMapping("/receipt/{id}/post")
    @Idempotent(operation = "purchase.receipt.post")
    @PreAuthorize("@authz.check('purchase:approve')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        purchaseService.postReceipt(id, CurrentUser.id());
        return ApiResponse.ok();
    }
}
