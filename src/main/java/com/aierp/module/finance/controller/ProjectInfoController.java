package com.aierp.module.finance.controller;

import com.aierp.common.web.BaseFinanceLedgerController;
import com.aierp.module.finance.entity.ProjectInfoEntity;
import com.aierp.module.finance.mapper.ProjectInfoMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "项目管理")
@RestController
@RequestMapping("/api/finance/project")
public class ProjectInfoController extends BaseFinanceLedgerController<ProjectInfoEntity> {

    private final ProjectInfoMapper baseMapper;

    public ProjectInfoController(ProjectInfoMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<ProjectInfoEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "name"};
    }
}
