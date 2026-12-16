package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.MfgCapacityEntity;
import com.aierp.module.mfg.mapper.MfgCapacityMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "产能管理")
@RestController
@RequestMapping("/api/mfg/capacity")
public class MfgCapacityController extends BaseMfgLedgerController<MfgCapacityEntity> {

    private final MfgCapacityMapper baseMapper;

    public MfgCapacityController(MfgCapacityMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<MfgCapacityEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "workcenter"};
    }
}
