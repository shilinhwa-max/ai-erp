package com.aierp.module.inventory.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** 序列号管理（V30） */
@Getter
@Setter
@TableName("inv_serial")
public class InvSerialEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private String serialNo;
    private String status;
    private Long warehouseId;
    private String docType;
    private Long docId;
    private LocalDate inDate;
    private String remark;
}
