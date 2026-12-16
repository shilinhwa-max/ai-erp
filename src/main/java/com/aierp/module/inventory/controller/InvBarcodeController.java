package com.aierp.module.inventory.controller;

import com.aierp.common.web.BaseInventoryLedgerController;
import com.aierp.module.inventory.entity.InvBarcodeEntity;
import com.aierp.module.inventory.mapper.InvBarcodeMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "库存条码")
@RestController
@RequestMapping("/api/inventory/barcode")
public class InvBarcodeController extends BaseInventoryLedgerController<InvBarcodeEntity> {

    private final InvBarcodeMapper baseMapper;

    public InvBarcodeController(InvBarcodeMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<InvBarcodeEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "barcode"};
    }
}
