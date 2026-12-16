package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 绩效考核（V29）：员工 + 期间唯一 */
@Getter
@Setter
@TableName("hr_performance")
public class HrPerformanceEntity extends BaseEntity {

    private Long empId;
    /** YYYY-MM */
    private String period;
    private BigDecimal score;
    /** A/B/C/D */
    private String grade;
    private String reviewer;
    private String comment;
}
