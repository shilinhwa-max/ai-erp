package com.aierp.module.quality.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.quality.entity.Qc8dEntity;
import com.aierp.module.quality.mapper.Qc8dMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "8D 报告")
@RestController
@RequestMapping("/api/qc/eightd")
public class Qc8dController extends BaseMfgLedgerController<Qc8dEntity> {

    private final Qc8dMapper baseMapper;

    public Qc8dController(Qc8dMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<Qc8dEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "title", "owner", "batch_no"};
    }
}
