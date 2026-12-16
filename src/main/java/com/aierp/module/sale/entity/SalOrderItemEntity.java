package com.aierp.module.sale.entity;

import com.aierp.common.base.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("sal_order_item")
public class SalOrderItemEntity extends BaseEntity {

    private Long orderId;
    private Integer lineNo;
    private Long materialId;
    private BigDecimal qty;
    private BigDecimal price;
    private BigDecimal amount;
    private BigDecimal qtyDelivered;
    private String remark;
}
