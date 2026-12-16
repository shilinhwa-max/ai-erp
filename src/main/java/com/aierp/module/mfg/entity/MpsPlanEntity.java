package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 主生产计划（V30） */
@Getter
@Setter
@TableName("mps_plan")
public class MpsPlanEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private String period;
    private BigDecimal planQty;
    private BigDecimal confirmedQty;
    private String status;
    private String remark;
}
