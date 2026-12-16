package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("base_unit")
public class UnitEntity extends BaseEntity {

    private String code;
    private String name;
    private Integer decimals;
    private Integer status;
}
