package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("base_supplier")
public class SupplierEntity extends BaseEntity {

    private String code;
    private String name;
    private String contact;
    private String phone;
    private String address;
    private String taxNo;
    private String email;
    private Integer paymentDays;
    private Long categoryId;
    private Integer status;
    private String remark;
}
