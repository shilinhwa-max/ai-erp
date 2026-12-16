package com.aierp.module.finance.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("fin_receivable")
public class FinReceivableEntity extends BaseEntity {

    private String docNo;
    private Long customerId;
    private String sourceType;
    private Long sourceDocId;
    private BigDecimal amount;
    private BigDecimal settledAmount;
    private LocalDate dueDate;
    private String status;
    private String remark;
}
