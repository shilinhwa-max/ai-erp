package com.aierp.module.inventory.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.inventory.dto.TransferSaveReq;
import com.aierp.module.inventory.entity.InvTransferEntity;
import com.aierp.module.inventory.entity.InvTransferItemEntity;
import com.aierp.module.inventory.service.TransferService;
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

@Tag(name = "库存调拨")
@RestController
@RequestMapping("/api/inventory/transfer")
@PreAuthorize("@authz.check('inventory:read')")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @GetMapping
    public ApiResponse<Page<InvTransferEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "20") long size,
                                                     @RequestParam(required = false) String status) {
        return ApiResponse.ok(transferService.page(page, size, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        InvTransferEntity transfer = transferService.require(id);
        List<InvTransferItemEntity> items = transferService.items(id);
        return ApiResponse.ok(Map.of("transfer", transfer, "items", items));
    }

    @PostMapping
    @Idempotent(operation = "inventory.transfer.create")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Long> create(@Valid @RequestBody TransferSaveReq req) {
        return ApiResponse.ok(transferService.create(req));
    }

    @PostMapping("/{id}/post")
    @Idempotent(operation = "inventory.transfer.post")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Void> post(@PathVariable Long id) {
        transferService.post(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        transferService.delete(id);
        return ApiResponse.ok();
    }
}
