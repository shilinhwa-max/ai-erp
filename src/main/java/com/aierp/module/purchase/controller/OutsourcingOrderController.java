package com.aierp.module.purchase.controller;

import com.aierp.common.web.BasePurchaseLedgerController;
import com.aierp.module.purchase.entity.OutsourcingOrderEntity;
import com.aierp.module.purchase.mapper.OutsourcingOrderMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "委外管理")
@RestController
@RequestMapping("/api/purchase/outsourcing")
public class OutsourcingOrderController extends BasePurchaseLedgerController<OutsourcingOrderEntity> {

    private final OutsourcingOrderMapper baseMapper;

    public OutsourcingOrderController(OutsourcingOrderMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<OutsourcingOrderEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "status"};
    }
}
