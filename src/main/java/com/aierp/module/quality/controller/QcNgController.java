package com.aierp.module.quality.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.quality.entity.QcNgEntity;
import com.aierp.module.quality.mapper.QcNgMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "不良品处置")
@RestController
@RequestMapping("/api/qc/ng")
public class QcNgController extends BaseMfgLedgerController<QcNgEntity> {

    private final QcNgMapper baseMapper;

    public QcNgController(QcNgMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<QcNgEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "inspection_code", "batch_no", "defect_type"};
    }
}
