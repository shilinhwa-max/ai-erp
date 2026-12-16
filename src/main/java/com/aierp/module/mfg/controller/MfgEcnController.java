package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.MfgEcnEntity;
import com.aierp.module.mfg.mapper.MfgEcnMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "工程变更")
@RestController
@RequestMapping("/api/mfg/ecn")
public class MfgEcnController extends BaseMfgLedgerController<MfgEcnEntity> {

    private final MfgEcnMapper baseMapper;

    public MfgEcnController(MfgEcnMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<MfgEcnEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "title"};
    }
}
