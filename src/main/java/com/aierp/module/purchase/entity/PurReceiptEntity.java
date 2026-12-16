package com.aierp.module.purchase.entity;

import com.aierp.common.base.BaseEntity;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("pur_receipt")
public class PurReceiptEntity extends BaseEntity {

    private String docNo;
    private Long orderId;
    private Long supplierId;
    private Long warehouseId;
    private LocalDate receiptDate;
    private String status;
    private String remark;
}
