package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.MpsPlanEntity;
import com.aierp.module.mfg.mapper.MpsPlanMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "主生产计划")
@RestController
@RequestMapping("/api/mfg/mps")
public class MpsPlanController extends BaseMfgLedgerController<MpsPlanEntity> {

    private final MpsPlanMapper baseMapper;

    public MpsPlanController(MpsPlanMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<MpsPlanEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "period"};
    }
}
