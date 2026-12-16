package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** 工程变更（V30） */
@Getter
@Setter
@TableName("mfg_ecn")
public class MfgEcnEntity extends BaseEntity {

    private String code;
    private String title;
    private Long materialId;
    private String changeType;
    private String reason;
    private String status;
    private String applicant;
    private LocalDate effectiveDate;
    private String remark;
}
