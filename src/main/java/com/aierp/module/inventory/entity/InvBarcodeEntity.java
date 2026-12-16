package com.aierp.module.inventory.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 库存条码（V30） */
@Getter
@Setter
@TableName("inv_barcode")
public class InvBarcodeEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private String barcode;
    private BigDecimal qty;
    private Long warehouseId;
    private String status;
    private String remark;
}
