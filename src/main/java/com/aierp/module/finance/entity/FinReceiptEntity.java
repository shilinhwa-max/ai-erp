package com.aierp.module.finance.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@TableName("fin_receipt")
public class FinReceiptEntity extends BaseEntity {

    private String docNo;
    private Long customerId;
    private BigDecimal amount;
    private LocalDate receivedDate;
    private String bank;
    private String status;
    private String remark;
}
