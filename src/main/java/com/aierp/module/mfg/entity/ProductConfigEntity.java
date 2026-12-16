package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** 产品配置（V30） */
@Getter
@Setter
@TableName("product_config")
public class ProductConfigEntity extends BaseEntity {

    private String code;
    private String name;
    private Long productMaterialId;
    private String optionsJson;
    private Integer status;
    private String remark;
}
