package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 保险福利（V30） */
@Getter
@Setter
@TableName("hr_insurance")
public class HrInsuranceEntity extends BaseEntity {

    private Long empId;
    private String type;
    private BigDecimal baseAmount;
    private BigDecimal companyAmount;
    private BigDecimal personalAmount;
    private String startPeriod;
    private String endPeriod;
    private String remark;
}
