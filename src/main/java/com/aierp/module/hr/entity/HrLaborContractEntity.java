package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** 人事合同（V30） */
@Getter
@Setter
@TableName("hr_labor_contract")
public class HrLaborContractEntity extends BaseEntity {

    private Long empId;
    private String contractNo;
    private String contractType;
    private LocalDate signDate;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private String remark;
}
