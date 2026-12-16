package com.aierp.module.hr.controller;

import com.aierp.common.web.BaseHrLedgerController;
import com.aierp.module.hr.entity.HrPerformanceEntity;
import com.aierp.module.hr.mapper.HrPerformanceMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "绩效考核")
@RestController
@RequestMapping("/api/hr/performance")
public class HrPerformanceController extends BaseHrLedgerController<HrPerformanceEntity> {

    private final HrPerformanceMapper baseMapper;

    public HrPerformanceController(HrPerformanceMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<HrPerformanceEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"period", "grade", "reviewer"};
    }
}
