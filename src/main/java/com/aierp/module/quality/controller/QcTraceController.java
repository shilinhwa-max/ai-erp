package com.aierp.module.quality.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.quality.entity.QcTraceEntity;
import com.aierp.module.quality.mapper.QcTraceMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "质量追溯")
@RestController
@RequestMapping("/api/qc/trace")
public class QcTraceController extends BaseMfgLedgerController<QcTraceEntity> {

    private final QcTraceMapper baseMapper;

    public QcTraceController(QcTraceMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<QcTraceEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[]{"code", "batch_no", "doc_type"};
    }
}
