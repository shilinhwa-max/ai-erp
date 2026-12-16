package com.aierp.module.inventory.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.inventory.entity.InvStockEntity;
import com.aierp.module.inventory.service.InventoryService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "库存")
@RestController
@RequestMapping("/api/inventory")
@PreAuthorize("@authz.check('inventory:read')")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/stock")
    public ApiResponse<Page<InvStockEntity>> pageStock(@RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "20") long size,
                                                       @RequestParam(required = false) Long warehouseId,
                                                       @RequestParam(required = false) Long materialId) {
        return ApiResponse.ok(inventoryService.pageStock(page, size, warehouseId, materialId));
    }

    /**
     * 流水对账（任务 B04）：返回 inv_stock 余额与流水推导不一致的清单；空数组即账实一致。
     */
    @GetMapping("/reconcile")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<Map<String, Object>>> reconcile() {
        return ApiResponse.ok(inventoryService.reconcile());
    }

    @GetMapping("/alerts")
    public ApiResponse<List<Map<String, Object>>> alerts() {
        return ApiResponse.ok(inventoryService.alerts());
    }

    @GetMapping("/monthly-weighted")
    public ApiResponse<Map<String, Object>> monthlyWeighted(@RequestParam(required = false) String period,
                                                            @RequestParam(required = false) Long warehouseId) {
        return ApiResponse.ok(inventoryService.monthlyWeighted(period, warehouseId));
    }
}
