package com.aierp.module.mfg.controller;

import com.aierp.common.web.BaseMfgLedgerController;
import com.aierp.module.mfg.entity.ProductConfigEntity;
import com.aierp.module.mfg.mapper.ProductConfigMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "产品配置")
@RestController
@RequestMapping("/api/mfg/product-config")
public class ProductConfigController extends BaseMfgLedgerController<ProductConfigEntity> {

    private final ProductConfigMapper baseMapper;

    public ProductConfigController(ProductConfigMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<ProductConfigEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "name"};
    }
}
