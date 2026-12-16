package com.aierp.module.finance.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("fin_payment_item")
public class FinPaymentItemEntity extends BaseEntity {

    private Long paymentId;
    private Long payableId;
    private BigDecimal amount;
}
