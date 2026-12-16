package com.aierp.module.quality.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.quality.entity.QcInspectionEntity;
import com.aierp.module.quality.mapper.QcInspectionMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "检验记录")
@RestController
@RequestMapping("/api/qc/inspection")
public class QcInspectionController extends BaseMfgLedgerController<QcInspectionEntity> {

    private final QcInspectionMapper baseMapper;

    public QcInspectionController(QcInspectionMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<QcInspectionEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "batch_no", "inspector"};
    }
}
