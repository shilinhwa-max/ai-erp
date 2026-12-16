package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("base_material")
public class MaterialEntity extends BaseEntity {

    private String code;
    private String name;
    private String spec;
    private Long unitId;
    private Long categoryId;
    private BigDecimal price;
    private BigDecimal costPrice;
    private BigDecimal safetyStock;
    private Integer status;
    private String remark;
}
