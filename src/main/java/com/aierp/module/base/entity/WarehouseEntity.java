package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("base_warehouse")
public class WarehouseEntity extends BaseEntity {

    private String code;
    private String name;
    private Long orgId;
    private String address;
    private String manager;
    private Integer status;
    private String remark;
}
