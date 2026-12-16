package com.aierp.module.sale.entity;

import com.aierp.common.base.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("sal_delivery")
public class SalDeliveryEntity extends BaseEntity {

    private String docNo;
    private Long orderId;
    private Long customerId;
    private Long warehouseId;
    private LocalDate deliveryDate;
    private String status;
    private String remark;
}
