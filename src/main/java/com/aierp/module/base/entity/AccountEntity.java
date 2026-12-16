package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("base_account")
public class AccountEntity extends BaseEntity {

    private Long parentId;
    private String code;
    private String name;
    private Integer direction;
    private Integer accountType;
    private Integer isLeaf;
    private Integer status;
}
