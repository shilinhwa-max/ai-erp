package com.aierp.module.hr.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DepartmentSaveReq {

    @NotBlank(message = "部门编码不能为空")
    private String deptCode;

    @NotBlank(message = "部门名称不能为空")
    private String name;

    private Long parentId;
    private Long managerId;
    private Integer status;
    private String remark;
}
