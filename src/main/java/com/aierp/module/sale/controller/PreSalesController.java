package com.aierp.module.sale.controller;

import com.aierp.common.web.BaseSaleLedgerController;
import com.aierp.module.sale.entity.PreSalesEntity;
import com.aierp.module.sale.mapper.PreSalesMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "售前分析")
@RestController
@RequestMapping("/api/sales/pre-sales")
public class PreSalesController extends BaseSaleLedgerController<PreSalesEntity> {

    private final PreSalesMapper baseMapper;

    public PreSalesController(PreSalesMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<PreSalesEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "project_name"};
    }
}
