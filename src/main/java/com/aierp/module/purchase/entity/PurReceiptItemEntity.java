package com.aierp.module.purchase.entity;

import com.aierp.common.base.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("pur_receipt_item")
public class PurReceiptItemEntity extends BaseEntity {

    private Long receiptId;
    private Long orderItemId;
    private Long materialId;
    private BigDecimal qty;
    private BigDecimal price;
}
