package com.aierp.module.base.excel;

import com.aierp.module.base.entity.MaterialEntity;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 物料 Excel 行：编码、名称、规格、单位ID、分类ID、售价、成本价、状态。
 */
@Data
public class MaterialExcelRow {

    private String code;
    private String name;
    private String spec;
    private Long unitId;
    private Long categoryId;
    private BigDecimal price;
    private BigDecimal costPrice;
    private Integer status;

    public MaterialEntity toEntity() {
        MaterialEntity entity = new MaterialEntity();
        entity.setCode(code);
        entity.setName(name);
        entity.setSpec(spec);
        entity.setUnitId(unitId);
        entity.setCategoryId(categoryId);
        entity.setPrice(price);
        entity.setCostPrice(costPrice);
        entity.setStatus(status);
        return entity;
    }
}
