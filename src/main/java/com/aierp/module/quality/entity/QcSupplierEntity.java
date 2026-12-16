package com.aierp.module.quality.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 供应商质量考核（V29） */
@Getter
@Setter
@TableName("qc_supplier")
public class QcSupplierEntity extends BaseEntity {

    private String code;
    private Long supplierId;
    /** 考核期间 YYYY-MM */
    private String period;
    private Integer batchCount;
    private Integer defectBatches;
    private BigDecimal score;
    /** A/B/C/D */
    private String grade;
    private String remark;
}
