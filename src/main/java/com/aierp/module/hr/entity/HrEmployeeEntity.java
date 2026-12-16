package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 员工档案 */
@Getter
@Setter
@TableName("hr_employee")
public class HrEmployeeEntity extends BaseEntity {

    private String empNo;
    private String name;
    /** M / F */
    private String gender;
    private Long deptId;
    private String position;
    private LocalDate hireDate;
    private LocalDate leaveDate;
    /** active / left */
    private String status;
    private String phone;
    private String email;
    private BigDecimal baseSalary;
    private String remark;
}
