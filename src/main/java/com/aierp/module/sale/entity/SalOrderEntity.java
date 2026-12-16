package com.aierp.module.sale.entity;

import com.aierp.common.base.BaseEntity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("sal_order")
public class SalOrderEntity extends BaseEntity {

    private String docNo;
    private Long customerId;
    private Long warehouseId;
    private LocalDate orderDate;
    private LocalDate expectDate;
    private BigDecimal totalAmount;
    private BigDecimal taxRate;
    private BigDecimal taxAmount;
    private BigDecimal netAmount;
    private String status;
    private String remark;

    /** 自定义字段扩展数据（JSON，key=field_key） */
    @JsonIgnore
    private String extJson;

    /** 自定义字段值（响应回显，非持久化列） */
    @TableField(exist = false)
    private Map<String, Object> ext;
}
