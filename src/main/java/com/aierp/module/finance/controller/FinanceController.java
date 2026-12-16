package com.aierp.module.finance.controller;

import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.finance.dto.FinPaymentSaveReq;
import com.aierp.module.finance.dto.FinReceiptSaveReq;
import com.aierp.module.finance.entity.FinPayableEntity;
import com.aierp.module.finance.entity.FinPaymentEntity;
import com.aierp.module.finance.entity.FinPaymentItemEntity;
import com.aierp.module.finance.entity.FinReceiptEntity;
import com.aierp.module.finance.entity.FinReceiptItemEntity;
import com.aierp.module.finance.entity.FinReceivableEntity;
import com.aierp.module.finance.service.FinanceService;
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

@Tag(name = "财务")
@RestController
@RequestMapping("/api/finance")
@PreAuthorize("@authz.check('finance:read')")
public class FinanceController {

    private final FinanceService financeService;

    public FinanceController(FinanceService financeService) {
        this.financeService = financeService;
    }

    // ============ 应收 ============

    @GetMapping("/receivable")
    public ApiResponse<Page<FinReceivableEntity>> pageReceivables(@RequestParam(defaultValue = "1") long page,
                                                                   @RequestParam(defaultValue = "20") long size,
                                                                   @RequestParam(required = false) String status,
                                                                   @RequestParam(required = false) Long customerId) {
        return ApiResponse.ok(financeService.pageReceivables(page, size, status, customerId));
    }

    @GetMapping("/receivable/overdue")
    public ApiResponse<List<FinReceivableEntity>> overdueReceivables(
            @RequestParam(required = false) Long customerId) {
        return ApiResponse.ok(financeService.overdueReceivables(customerId));
    }

    // ============ 收款 ============

    @GetMapping("/receipt")
    public ApiResponse<Page<FinReceiptEntity>> pageReceipts(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "20") long size,
                                                            @RequestParam(required = false) String status) {
        return ApiResponse.ok(financeService.pageReceipts(page, size, status));
    }

    @GetMapping("/receipt/{id}/items")
    public ApiResponse<List<FinReceiptItemEntity>> getReceiptItems(@PathVariable Long id) {
        return ApiResponse.ok(financeService.getReceiptItems(id));
    }

    @PostMapping("/receipt")
    @Idempotent(operation = "finance.receipt.create")
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Long> createReceipt(@Valid @RequestBody FinReceiptSaveReq req) {
        return ApiResponse.ok(financeService.createReceipt(req));
    }

    @PostMapping("/receipt/{id}/submit")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> submitReceipt(@PathVariable Long id) {
        financeService.transitionReceipt(id, DocStateMachine.SUBMITTED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/receipt/{id}/approve")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> approveReceipt(@PathVariable Long id) {
        financeService.transitionReceipt(id, DocStateMachine.APPROVED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/receipt/{id}/post")
    @Idempotent(operation = "finance.receipt.post")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> postReceipt(@PathVariable Long id) {
        financeService.postReceipt(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    // ============ 应付 ============

    @GetMapping("/payable")
    public ApiResponse<Page<FinPayableEntity>> pagePayables(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "20") long size,
                                                            @RequestParam(required = false) String status,
                                                            @RequestParam(required = false) Long supplierId) {
        return ApiResponse.ok(financeService.pagePayables(page, size, status, supplierId));
    }

    @GetMapping("/payable/overdue")
    public ApiResponse<List<FinPayableEntity>> overduePayables(
            @RequestParam(required = false) Long supplierId) {
        return ApiResponse.ok(financeService.overduePayables(supplierId));
    }

    // ============ 付款 ============

    @GetMapping("/payment")
    public ApiResponse<Page<FinPaymentEntity>> pagePayments(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "20") long size,
                                                            @RequestParam(required = false) String status) {
        return ApiResponse.ok(financeService.pagePayments(page, size, status));
    }

    @GetMapping("/payment/{id}/items")
    public ApiResponse<List<FinPaymentItemEntity>> getPaymentItems(@PathVariable Long id) {
        return ApiResponse.ok(financeService.getPaymentItems(id));
    }

    @PostMapping("/payment")
    @Idempotent(operation = "finance.payment.create")
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Long> createPayment(@Valid @RequestBody FinPaymentSaveReq req) {
        return ApiResponse.ok(financeService.createPayment(req));
    }

    @PostMapping("/payment/{id}/submit")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> submitPayment(@PathVariable Long id) {
        financeService.transitionPayment(id, DocStateMachine.SUBMITTED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/payment/{id}/approve")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> approvePayment(@PathVariable Long id) {
        financeService.transitionPayment(id, DocStateMachine.APPROVED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/payment/{id}/post")
    @Idempotent(operation = "finance.payment.post")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> postPayment(@PathVariable Long id) {
        financeService.postPayment(id, CurrentUser.id());
        return ApiResponse.ok();
    }
}
