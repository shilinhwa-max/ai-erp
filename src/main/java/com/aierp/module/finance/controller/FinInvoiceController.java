package com.aierp.module.finance.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.finance.dto.InvoiceSaveReq;
import com.aierp.module.finance.entity.FinInvoiceEntity;
import com.aierp.module.finance.service.FinInvoiceService;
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

/**
 * 发票台账（采购/销售）。
 */
@Tag(name = "发票台账")
@RestController
@RequestMapping("/api/finance/invoice")
@PreAuthorize("@authz.check('finance:read')")
public class FinInvoiceController {

    private final FinInvoiceService service;

    public FinInvoiceController(FinInvoiceService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Page<FinInvoiceEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "10") long size,
                                                    @RequestParam(required = false) String type) {
        return ApiResponse.ok(service.page(page, size, type));
    }

    @PostMapping
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Long> create(@Valid @RequestBody InvoiceSaveReq req) {
        return ApiResponse.ok(service.create(req));
    }

    @PostMapping("/{id}/register")
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Void> register(@PathVariable Long id) {
        service.register(id);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('finance:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok(null);
    }
}
