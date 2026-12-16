package com.aierp.module.quality.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.quality.entity.QcSupplierEntity;
import com.aierp.module.quality.mapper.QcSupplierMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "供应商质量考核")
@RestController
@RequestMapping("/api/qc/supplier")
public class QcSupplierController extends BaseMfgLedgerController<QcSupplierEntity> {

    private final QcSupplierMapper baseMapper;

    public QcSupplierController(QcSupplierMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<QcSupplierEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "period", "grade"};
    }
}
