package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 产能管理（V30） */
@Getter
@Setter
@TableName("mfg_capacity")
public class MfgCapacityEntity extends BaseEntity {

    private String code;
    private String workcenter;
    private String period;
    private BigDecimal availableHours;
    private BigDecimal loadHours;
    private BigDecimal efficiency;
    private String remark;
}
