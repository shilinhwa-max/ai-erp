package com.aierp.module.inventory.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 借用归还（V30） */
@Getter
@Setter
@TableName("loan_return")
public class LoanReturnEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private BigDecimal qty;
    private String borrower;
    private LocalDate borrowDate;
    private LocalDate dueDate;
    private LocalDate returnDate;
    private String status;
    private String remark;
}
