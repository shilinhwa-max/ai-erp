package com.aierp.module.inventory.controller;

import com.aierp.common.web.BaseInventoryLedgerController;
import com.aierp.module.inventory.entity.InvSerialEntity;
import com.aierp.module.inventory.mapper.InvSerialMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "序列号管理")
@RestController
@RequestMapping("/api/inventory/serial")
public class InvSerialController extends BaseInventoryLedgerController<InvSerialEntity> {

    private final InvSerialMapper baseMapper;

    public InvSerialController(InvSerialMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<InvSerialEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "serial_no"};
    }
}
