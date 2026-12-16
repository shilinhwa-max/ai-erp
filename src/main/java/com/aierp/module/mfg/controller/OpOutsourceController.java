package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.OpOutsourceEntity;
import com.aierp.module.mfg.mapper.OpOutsourceMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "工序委外")
@RestController
@RequestMapping("/api/mfg/op-outsource")
public class OpOutsourceController extends BaseMfgLedgerController<OpOutsourceEntity> {

    private final OpOutsourceMapper baseMapper;

    public OpOutsourceController(OpOutsourceMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<OpOutsourceEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "process_name"};
    }
}
