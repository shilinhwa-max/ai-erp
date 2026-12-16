package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 培训管理（V30） */
@Getter
@Setter
@TableName("hr_training")
public class HrTrainingEntity extends BaseEntity {

    private String code;
    private String title;
    private String trainer;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal hours;
    private Integer attendees;
    private String status;
    private String remark;
}
