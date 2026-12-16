package com.aierp.module.purchase.entity;

import com.aierp.common.base.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("pur_order_item")
public class PurOrderItemEntity extends BaseEntity {

    private Long orderId;
    private Integer lineNo;
    private Long materialId;
    private BigDecimal qty;
    private BigDecimal price;
    private BigDecimal amount;
    private BigDecimal qtyReceived;
    private String remark;
}
