package com.aierp.module.quality.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 检验记录 IQC / IPQC / OQC（V29） */
@Getter
@Setter
@TableName("qc_inspection")
public class QcInspectionEntity extends BaseEntity {

    private String code;
    private String inspectType;
    private Long materialId;
    private String batchNo;
    private BigDecimal qty;
    private BigDecimal sampleQty;
    private BigDecimal defectQty;
    /** pass / fail */
    private String result;
    private String inspector;
    private LocalDate inspectDate;
    private String remark;
}
