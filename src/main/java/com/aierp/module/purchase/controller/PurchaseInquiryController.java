package com.aierp.module.purchase.controller;

import com.aierp.common.web.BasePurchaseLedgerController;
import com.aierp.module.purchase.entity.PurchaseInquiryEntity;
import com.aierp.module.purchase.mapper.PurchaseInquiryMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "采购询价")
@RestController
@RequestMapping("/api/purchase/inquiry")
public class PurchaseInquiryController extends BasePurchaseLedgerController<PurchaseInquiryEntity> {

    private final PurchaseInquiryMapper baseMapper;

    public PurchaseInquiryController(PurchaseInquiryMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<PurchaseInquiryEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "status"};
    }
}
