package com.aierp.module.hr.controller;

import com.aierp.common.web.BaseHrLedgerController;
import com.aierp.module.hr.entity.HrTrainingEntity;
import com.aierp.module.hr.mapper.HrTrainingMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "培训管理")
@RestController
@RequestMapping("/api/hr/training")
public class HrTrainingController extends BaseHrLedgerController<HrTrainingEntity> {

    private final HrTrainingMapper baseMapper;

    public HrTrainingController(HrTrainingMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<HrTrainingEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "title"};
    }
}
