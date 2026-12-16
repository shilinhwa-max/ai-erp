package com.aierp.module.finance.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.finance.dto.VoucherSaveReq;
import com.aierp.module.finance.entity.FinVoucherEntity;
import com.aierp.module.finance.service.GlService;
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

import java.util.Map;

/**
 * 总账：凭证 + 报表（试算平衡/利润表/资产负债表/账龄）。
 */
@Tag(name = "总账")
@RestController
@RequestMapping("/api/finance/gl")
@PreAuthorize("@authz.check('finance:read')")
public class GlController {

    private final GlService service;

    public GlController(GlService service) {
        this.service = service;
    }

    @GetMapping("/voucher")
    public ApiResponse<Page<FinVoucherEntity>> pageVouchers(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "10") long size,
                                                            @RequestParam(required = false) String period) {
        return ApiResponse.ok(service.pageVouchers(page, size, period));
    }

    @GetMapping("/voucher/{id}")
    public ApiResponse<Map<String, Object>> voucherDetail(@PathVariable Long id) {
        return ApiResponse.ok(service.voucherDetail(id));
    }

    @PostMapping("/voucher")
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Long> createVoucher(@Valid @RequestBody VoucherSaveReq req) {
        return ApiResponse.ok(service.createVoucher(req));
    }

    @PostMapping("/voucher/{id}/post")
    @PreAuthorize("@authz.check('finance:approve')")
    public ApiResponse<Void> postVoucher(@PathVariable Long id) {
        service.postVoucher(id);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/voucher/{id}")
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Void> deleteVoucher(@PathVariable Long id) {
        service.deleteVoucher(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/trial-balance")
    public ApiResponse<Map<String, Object>> trialBalance(@RequestParam(required = false) String period) {
        return ApiResponse.ok(service.trialBalance(period));
    }

    @GetMapping("/income-statement")
    public ApiResponse<Map<String, Object>> incomeStatement(@RequestParam(required = false) String period) {
        return ApiResponse.ok(service.incomeStatement(period));
    }

    @GetMapping("/balance-sheet")
    public ApiResponse<Map<String, Object>> balanceSheet(@RequestParam(required = false) String period) {
        return ApiResponse.ok(service.balanceSheet(period));
    }

    @GetMapping("/aging")
    public ApiResponse<Map<String, Object>> aging(@RequestParam(defaultValue = "receivable") String type) {
        return ApiResponse.ok(service.aging(type));
    }
}
