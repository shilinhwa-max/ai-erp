package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.MfgEquipmentEntity;
import com.aierp.module.mfg.mapper.MfgEquipmentMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "设备台账")
@RestController
@RequestMapping("/api/mfg/equipment")
public class MfgEquipmentController extends BaseMfgLedgerController<MfgEquipmentEntity> {

    private final MfgEquipmentMapper baseMapper;

    public MfgEquipmentController(MfgEquipmentMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<MfgEquipmentEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "name", "type", "location"};
    }
}
