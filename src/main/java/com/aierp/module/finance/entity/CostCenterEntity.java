package com.aierp.module.finance.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 成本中心（V30） */
@Getter
@Setter
@TableName("cost_center")
public class CostCenterEntity extends BaseEntity {

    private String code;
    private String name;
    private String type;
    private String owner;
    private String period;
    private BigDecimal budget;
    private BigDecimal used;
    private String remark;
}
