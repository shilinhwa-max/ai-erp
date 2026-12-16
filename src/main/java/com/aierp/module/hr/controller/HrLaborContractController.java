package com.aierp.module.hr.controller;

import com.aierp.common.web.BaseHrLedgerController;
import com.aierp.module.hr.entity.HrLaborContractEntity;
import com.aierp.module.hr.mapper.HrLaborContractMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "人事合同")
@RestController
@RequestMapping("/api/hr/labor-contract")
public class HrLaborContractController extends BaseHrLedgerController<HrLaborContractEntity> {

    private final HrLaborContractMapper baseMapper;

    public HrLaborContractController(HrLaborContractMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<HrLaborContractEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"contract_no", "contract_type"};
    }
}
