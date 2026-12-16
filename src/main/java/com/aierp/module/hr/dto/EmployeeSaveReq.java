package com.aierp.module.hr.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
public class EmployeeSaveReq {

    @NotBlank(message = "工号不能为空")
    private String empNo;

    @NotBlank(message = "姓名不能为空")
    private String name;

    private String gender;
    private Long deptId;
    private String position;
    private LocalDate hireDate;
    private LocalDate leaveDate;
    private String phone;
    private String email;

    @DecimalMin(value = "0", message = "基本工资不能为负")
    private BigDecimal baseSalary;

    private String remark;
}
