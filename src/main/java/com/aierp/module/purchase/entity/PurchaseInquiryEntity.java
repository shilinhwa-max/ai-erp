package com.aierp.module.purchase.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 采购询价（V30） */
@Getter
@Setter
@TableName("purchase_inquiry")
public class PurchaseInquiryEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private BigDecimal qty;
    private Long supplierId;
    private BigDecimal quotePrice;
    private LocalDate quoteDate;
    private LocalDate validUntil;
    private String status;
    private String remark;
}
