package com.aierp.module.sale.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 售前分析（V30） */
@Getter
@Setter
@TableName("pre_sales")
public class PreSalesEntity extends BaseEntity {

    private String code;
    private Long customerId;
    private String projectName;
    private String requirement;
    private BigDecimal estimatedAmount;
    private Integer winRate;
    private String stage;
    private String owner;
    private LocalDate expectDate;
    private String remark;
}
