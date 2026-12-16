package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** 部门 */
@Getter
@Setter
@TableName("hr_department")
public class HrDepartmentEntity extends BaseEntity {

    private String deptCode;
    private String name;
    private Long parentId;
    private Long managerId;
    private Integer status;
    private String remark;
}
