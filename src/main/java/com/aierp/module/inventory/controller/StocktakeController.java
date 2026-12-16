package com.aierp.module.inventory.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.inventory.dto.StocktakeSaveReq;
import com.aierp.module.inventory.entity.InvStocktakeEntity;
import com.aierp.module.inventory.entity.InvStocktakeItemEntity;
import com.aierp.module.inventory.service.StocktakeService;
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

@Tag(name = "库存盘点")
@RestController
@RequestMapping("/api/inventory/stocktake")
@PreAuthorize("@authz.check('inventory:read')")
public class StocktakeController {

    private final StocktakeService stocktakeService;

    public StocktakeController(StocktakeService stocktakeService) {
        this.stocktakeService = stocktakeService;
    }

    @GetMapping
    public ApiResponse<Page<InvStocktakeEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                      @RequestParam(defaultValue = "20") long size,
                                                      @RequestParam(required = false) String status) {
        return ApiResponse.ok(stocktakeService.page(page, size, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        InvStocktakeEntity stocktake = stocktakeService.require(id);
        List<InvStocktakeItemEntity> items = stocktakeService.items(id);
        return ApiResponse.ok(Map.of("stocktake", stocktake, "items", items));
    }

    @PostMapping
    @Idempotent(operation = "inventory.stocktake.create")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Long> create(@Valid @RequestBody StocktakeSaveReq req) {
        return ApiResponse.ok(stocktakeService.create(req));
    }

    @PostMapping("/{id}/post")
    @Idempotent(operation = "inventory.stocktake.post")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        stocktakeService.post(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        stocktakeService.delete(id);
        return ApiResponse.ok();
    }
}
