package com.aierp.module.mfg.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.module.mfg.dto.MfgOrderSaveReq;
import com.aierp.module.mfg.entity.MfgOrderEntity;
import com.aierp.module.mfg.entity.MfgOrderMaterialEntity;
import com.aierp.module.mfg.service.MfgOrderService;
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

@Tag(name = "生产-生产订单")
@RestController
@RequestMapping("/api/mfg/order")
@PreAuthorize("@authz.check('mfg:read')")
public class MfgOrderController {

    private final MfgOrderService orderService;

    public MfgOrderController(MfgOrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public ApiResponse<Page<MfgOrderEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "20") long size,
                                                  @RequestParam(required = false) String status,
                                                  @RequestParam(required = false) Long materialId) {
        return ApiResponse.ok(orderService.page(page, size, status, materialId));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        MfgOrderEntity order = orderService.require(id);
        List<MfgOrderMaterialEntity> materials = orderService.materials(id);
        return ApiResponse.ok(Map.of("order", order, "materials", materials,
                "materialCost", orderService.materialCost(id)));
    }

    @PostMapping
    @Idempotent(operation = "mfg.order.create")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Long> create(@Valid @RequestBody MfgOrderSaveReq req) {
        return ApiResponse.ok(orderService.create(req));
    }

    @PostMapping("/{id}/release")
    @Idempotent(operation = "mfg.order.release")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> release(@PathVariable Long id) {
        orderService.release(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> close(@PathVariable Long id) {
        orderService.close(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> cancel(@PathVariable Long id) {
        orderService.cancel(id);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        orderService.delete(id);
        return ApiResponse.ok();
    }
}
