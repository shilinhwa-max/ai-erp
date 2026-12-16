package com.aierp.module.sale.entity;

import com.aierp.common.base.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("sal_delivery_item")
public class SalDeliveryItemEntity extends BaseEntity {

    private Long deliveryId;
    private Long orderItemId;
    private Long materialId;
    private BigDecimal qty;
    private BigDecimal price;
    private BigDecimal unitCost;
    private BigDecimal totalCost;
}
