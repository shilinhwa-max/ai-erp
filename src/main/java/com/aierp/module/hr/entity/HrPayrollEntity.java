package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 月度工资 */
@Getter
@Setter
@TableName("hr_payroll")
public class HrPayrollEntity extends BaseEntity {

    /** YYYY-MM */
    private String period;
    private Long empId;
    private BigDecimal baseSalary;
    private BigDecimal bonus;
    private BigDecimal deduction;
    private BigDecimal socialInsurance;
    private BigDecimal grossPay;
    private BigDecimal netPay;
    /** draft / confirmed / paid */
    private String status;
    private String remark;
}
