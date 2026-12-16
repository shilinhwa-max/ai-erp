package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.MfgRoutingEntity;
import com.aierp.module.mfg.mapper.MfgRoutingMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "工艺路线")
@RestController
@RequestMapping("/api/mfg/routing")
public class MfgRoutingController extends BaseMfgLedgerController<MfgRoutingEntity> {

    private final MfgRoutingMapper baseMapper;

    public MfgRoutingController(MfgRoutingMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<MfgRoutingEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "name", "version"};
    }
}
