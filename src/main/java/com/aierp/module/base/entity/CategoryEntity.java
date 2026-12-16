package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("base_category")
public class CategoryEntity extends BaseEntity {

    private Long parentId;
    private String code;
    private String name;
    private Integer type;
    private Integer status;
}
