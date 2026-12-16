package com.aierp.module.finance.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 项目管理（V30） */
@Getter
@Setter
@TableName("project_info")
public class ProjectInfoEntity extends BaseEntity {

    private String code;
    private String name;
    private Long customerId;
    private String manager;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal budget;
    private BigDecimal actualCost;
    private String status;
    private String remark;
}
