package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 生产订单用料（BOM 展开结果 + 领退料累计） */
@Getter
@Setter
@TableName("mfg_order_material")
public class MfgOrderMaterialEntity extends BaseEntity {

    private Long orderId;
    private Integer lineNo;
    private Long materialId;
    private BigDecimal requiredQty;
    private BigDecimal issuedQty;
    private BigDecimal returnedQty;
    private BigDecimal unitCost;
    private String remark;
}
