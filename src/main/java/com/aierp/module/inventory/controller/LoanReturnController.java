package com.aierp.module.inventory.controller;

import com.aierp.common.web.BaseInventoryLedgerController;
import com.aierp.module.inventory.entity.LoanReturnEntity;
import com.aierp.module.inventory.mapper.LoanReturnMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "借用归还")
@RestController
@RequestMapping("/api/inventory/loan")
public class LoanReturnController extends BaseInventoryLedgerController<LoanReturnEntity> {

    private final LoanReturnMapper baseMapper;

    public LoanReturnController(LoanReturnMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<LoanReturnEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "borrower"};
    }
}
