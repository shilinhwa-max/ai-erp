package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 工序委外（V30） */
@Getter
@Setter
@TableName("op_outsource")
public class OpOutsourceEntity extends BaseEntity {

    private String code;
    private String processName;
    private Long materialId;
    private Long supplierId;
    private BigDecimal qty;
    private LocalDate outDate;
    private LocalDate dueDate;
    private String status;
    private String remark;
}
