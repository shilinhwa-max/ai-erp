package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** 生产订单 */
@Getter
@Setter
@TableName("mfg_order")
public class MfgOrderEntity extends BaseEntity {

    private String docNo;
    private Long materialId;
    private Long bomId;
    private BigDecimal planQty;
    private BigDecimal completedQty;
    private Long warehouseId;
    private Long targetWarehouseId;
    private LocalDate planStartDate;
    private LocalDate planEndDate;
    /** draft / released / in_progress / completed / closed / cancelled */
    private String status;
    private String remark;

    @JsonIgnore
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;
}
