package com.aierp.module.base.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@TableName("base_customer")
public class CustomerEntity extends BaseEntity {

    private String code;
    private String name;
    private String contact;
    private String phone;
    private String address;
    private String taxNo;
    private String email;
    private BigDecimal creditLimit;
    private Integer creditDays;
    private Long categoryId;
    private Integer status;
    private String remark;
}
