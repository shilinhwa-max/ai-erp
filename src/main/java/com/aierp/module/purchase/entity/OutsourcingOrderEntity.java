package com.aierp.module.purchase.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 委外管理（V30） */
@Getter
@Setter
@TableName("outsourcing_order")
public class OutsourcingOrderEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private Long supplierId;
    private BigDecimal qty;
    private LocalDate outDate;
    private LocalDate dueDate;
    private BigDecimal inQty;
    private String status;
    private String remark;
}
