package com.aierp.module.quality.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 检验标准与抽样方案（V29） */
@Getter
@Setter
@TableName("qc_standard")
public class QcStandardEntity extends BaseEntity {

    private String code;
    private String name;
    private Long materialId;
    /** IQC / IPQC / OQC */
    private String inspectType;
    private String samplePlan;
    private BigDecimal aql;
    private Integer status;
    private String remark;
}
