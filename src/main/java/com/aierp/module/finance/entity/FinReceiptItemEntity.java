package com.aierp.module.finance.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_receipt_item")
public class FinReceiptItemEntity extends BaseEntity {

    private Long receiptId;
    private Long receivableId;
    private BigDecimal amount;
}
