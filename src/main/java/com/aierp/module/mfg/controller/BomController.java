package com.aierp.module.mfg.controller;

import com.aierp.common.idempotency.Idempotent;
import com.aierp.common.response.ApiResponse;
import com.aierp.module.mfg.dto.BomSaveReq;
import com.aierp.module.mfg.entity.MfgBomEntity;
import com.aierp.module.mfg.entity.MfgBomItemEntity;
import com.aierp.module.mfg.service.BomService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Tag(name = "生产-BOM")
@RestController
@RequestMapping("/api/mfg/bom")
@PreAuthorize("@authz.check('mfg:read')")
public class BomController {

    private final BomService bomService;

    public BomController(BomService bomService) {
        this.bomService = bomService;
    }

    @GetMapping
    public ApiResponse<Page<MfgBomEntity>> page(@RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "20") long size,
                                                @RequestParam(required = false) Long materialId,
                                                @RequestParam(required = false) String status) {
        return ApiResponse.ok(bomService.page(page, size, materialId, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        MfgBomEntity bom = bomService.require(id);
        List<MfgBomItemEntity> items = bomService.items(id);
        return ApiResponse.ok(Map.of("bom", bom, "items", items));
    }

    @PostMapping
    @Idempotent(operation = "mfg.bom.create")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Long> create(@Valid @RequestBody BomSaveReq req) {
        return ApiResponse.ok(bomService.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Void> update(@PathVariable Long id, @Valid @RequestBody BomSaveReq req) {
        bomService.update(id, req);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/enable")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> enable(@PathVariable Long id) {
        bomService.enable(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/disable")
    @PreAuthorize("@authz.check('mfg:approve')")
    public ApiResponse<Void> disable(@PathVariable Long id) {
        bomService.disable(id);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('mfg:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        bomService.delete(id);
        return ApiResponse.ok();
    }

    /** 多层展开：查看某成品在指定数量下的末级用料 */
    @GetMapping("/explode")
    public ApiResponse<List<BomService.ExplodeRow>> explode(@RequestParam Long materialId,
                                                            @RequestParam(defaultValue = "1") BigDecimal qty) {
        return ApiResponse.ok(bomService.explode(materialId, qty));
    }
}
