package com.aierp.module.quality.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 不良品处置与放行（V29） */
@Getter
@Setter
@TableName("qc_ng")
public class QcNgEntity extends BaseEntity {

    private String code;
    private String inspectionCode;
    private Long materialId;
    private String batchNo;
    private BigDecimal qty;
    private String defectType;
    /** rework / scrap / return / concession */
    private String disposition;
    /** open / closed */
    private String status;
    private String handler;
    private String remark;
}
