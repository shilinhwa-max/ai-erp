package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** 设备台账（V29） */
@Getter
@Setter
@TableName("mfg_equipment")
public class MfgEquipmentEntity extends BaseEntity {

    private String code;
    private String name;
    private String type;
    private String location;
    /** running / idle / maintenance / scrapped */
    private String status;
    private LocalDate purchaseDate;
    private Integer maintainCycleDays;
    private LocalDate lastMaintainDate;
    private String remark;
}
