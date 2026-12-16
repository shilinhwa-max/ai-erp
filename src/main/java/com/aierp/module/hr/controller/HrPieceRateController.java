package com.aierp.module.hr.controller;

import com.aierp.common.web.BaseHrLedgerController;
import com.aierp.module.hr.entity.HrPieceRateEntity;
import com.aierp.module.hr.mapper.HrPieceRateMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "计件工资")
@RestController
@RequestMapping("/api/hr/piece-rate")
public class HrPieceRateController extends BaseHrLedgerController<HrPieceRateEntity> {

    private final HrPieceRateMapper baseMapper;

    public HrPieceRateController(HrPieceRateMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<HrPieceRateEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"period", "process_name"};
    }
}
