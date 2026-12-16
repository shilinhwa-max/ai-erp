package com.aierp.module.sale.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.sale.dto.SalReturnSaveReq;
import com.aierp.module.sale.entity.SalReturnEntity;
import com.aierp.module.sale.entity.SalReturnItemEntity;
import com.aierp.module.sale.service.SaleReturnService;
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

@Tag(name = "销售退货")
@RestController
@RequestMapping("/api/sale/return")
@PreAuthorize("@authz.check('sale:read')")
public class SaleReturnController {

    private final SaleReturnService saleReturnService;

    public SaleReturnController(SaleReturnService saleReturnService) {
        this.saleReturnService = saleReturnService;
    }

    @GetMapping
    public ApiResponse<Page<SalReturnEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "20") long size,
                                                   @RequestParam(required = false) String status) {
        return ApiResponse.ok(saleReturnService.page(page, size, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        SalReturnEntity doc = saleReturnService.require(id);
        List<SalReturnItemEntity> items = saleReturnService.items(id);
        return ApiResponse.ok(Map.of("saleReturn", doc, "items", items));
    }

    @PostMapping
    @Idempotent(operation = "sale.return.create")
    @PreAuthorize("@authz.check('sale:write')")
    public ApiResponse<Long> create(@Valid @RequestBody SalReturnSaveReq req) {
        return ApiResponse.ok(saleReturnService.create(req));
    }

    @PostMapping("/{id}/post")
    @Idempotent(operation = "sale.return.post")
    @PreAuthorize("@authz.check('sale:approve')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        saleReturnService.post(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('sale:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        saleReturnService.delete(id);
        return ApiResponse.ok();
    }
}
