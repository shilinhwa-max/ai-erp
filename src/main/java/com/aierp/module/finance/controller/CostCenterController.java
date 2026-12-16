package com.aierp.module.finance.controller;

import com.aierp.common.web.BaseFinanceLedgerController;
import com.aierp.module.finance.entity.CostCenterEntity;
import com.aierp.module.finance.mapper.CostCenterMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "成本中心")
@RestController
@RequestMapping("/api/finance/cost-center")
public class CostCenterController extends BaseFinanceLedgerController<CostCenterEntity> {

    private final CostCenterMapper baseMapper;

    public CostCenterController(CostCenterMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<CostCenterEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "name"};
    }
}
