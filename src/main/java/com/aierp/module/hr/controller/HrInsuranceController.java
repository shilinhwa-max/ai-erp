package com.aierp.module.hr.controller;

import com.aierp.common.web.BaseHrLedgerController;
import com.aierp.module.hr.entity.HrInsuranceEntity;
import com.aierp.module.hr.mapper.HrInsuranceMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "保险福利")
@RestController
@RequestMapping("/api/hr/insurance")
public class HrInsuranceController extends BaseHrLedgerController<HrInsuranceEntity> {

    private final HrInsuranceMapper baseMapper;

    public HrInsuranceController(HrInsuranceMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<HrInsuranceEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"type", "start_period"};
    }
}
