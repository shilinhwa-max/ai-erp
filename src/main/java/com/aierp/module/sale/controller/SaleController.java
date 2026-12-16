package com.aierp.module.sale.controller;

import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.sale.dto.SalDeliverySaveReq;
import com.aierp.module.sale.dto.SalOrderSaveReq;
import com.aierp.module.sale.entity.SalDeliveryEntity;
import com.aierp.module.sale.entity.SalDeliveryItemEntity;
import com.aierp.module.sale.entity.SalOrderEntity;
import com.aierp.module.sale.entity.SalOrderItemEntity;
import com.aierp.module.sale.service.SaleService;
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

@Tag(name = "销售")
@RestController
@RequestMapping("/api/sale")
@PreAuthorize("@authz.check('sale:read')")
public class SaleController {

    private final SaleService saleService;

    public SaleController(SaleService saleService) {
        this.saleService = saleService;
    }

    @GetMapping("/order")
    public ApiResponse<Page<SalOrderEntity>> pageOrders(@RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "20") long size,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) Long customerId) {
        return ApiResponse.ok(saleService.pageOrders(page, size, status, customerId));
    }

    @GetMapping("/order/{id}")
    public ApiResponse<Map<String, Object>> getOrder(@PathVariable Long id) {
        SalOrderEntity order = saleService.getOrder(id);
        List<SalOrderItemEntity> items = saleService.getOrderItems(id);
        return ApiResponse.ok(Map.of("order", order, "items", items));
    }

    @PostMapping("/order")
    @Idempotent(operation = "sale.order.create")
    @PreAuthorize("@authz.check('sale:write')")
    public ApiResponse<Long> createOrder(@Valid @RequestBody SalOrderSaveReq req) {
        return ApiResponse.ok(saleService.createOrder(req));
    }

    @PostMapping("/order/{id}/submit")
    @PreAuthorize("@authz.check('sale:write')")
    public ApiResponse<Void> submit(@PathVariable Long id) {
        saleService.transition(id, DocStateMachine.SUBMITTED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/order/{id}/approve")
    @PreAuthorize("@authz.check('sale:approve')")
    public ApiResponse<Void> approve(@PathVariable Long id) {
        saleService.transition(id, DocStateMachine.APPROVED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/order/{id}/close")
    @PreAuthorize("@authz.check('sale:approve')")
    public ApiResponse<Void> close(@PathVariable Long id) {
        saleService.transition(id, DocStateMachine.CLOSED, CurrentUser.id());
        return ApiResponse.ok();
    }

    @GetMapping("/delivery")
    public ApiResponse<Page<SalDeliveryEntity>> pageDeliveries(@RequestParam(defaultValue = "1") long page,
                                                               @RequestParam(defaultValue = "20") long size,
                                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(saleService.pageDeliveries(page, size, status));
    }

    @GetMapping("/delivery/{id}")
    public ApiResponse<Map<String, Object>> getDelivery(@PathVariable Long id) {
        SalDeliveryEntity delivery = saleService.getDelivery(id);
        List<SalDeliveryItemEntity> items = saleService.getDeliveryItems(id);
        return ApiResponse.ok(Map.of("delivery", delivery, "items", items));
    }

    @PostMapping("/delivery")
    @Idempotent(operation = "sale.delivery.create")
    @PreAuthorize("@authz.check('sale:write')")
    public ApiResponse<Long> createDelivery(@Valid @RequestBody SalDeliverySaveReq req) {
        return ApiResponse.ok(saleService.createDelivery(req));
    }

    @PostMapping("/delivery/{id}/post")
    @Idempotent(operation = "sale.delivery.post")
    @PreAuthorize("@authz.check('sale:approve')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        saleService.postDelivery(id, CurrentUser.id());
        return ApiResponse.ok();
    }
}
