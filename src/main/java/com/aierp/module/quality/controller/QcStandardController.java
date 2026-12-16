package com.aierp.module.quality.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.quality.entity.QcStandardEntity;
import com.aierp.module.quality.mapper.QcStandardMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "检验标准")
@RestController
@RequestMapping("/api/qc/standard")
public class QcStandardController extends BaseMfgLedgerController<QcStandardEntity> {

    private final QcStandardMapper baseMapper;

    public QcStandardController(QcStandardMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<QcStandardEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "name", "sample_plan"};
    }
}
