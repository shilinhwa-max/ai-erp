package com.aierp.module.quality.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 质量追溯（批次 / 序列号）（V29） */
@Getter
@Setter
@TableName("qc_trace")
public class QcTraceEntity extends BaseEntity {

    private String code;
    private Long materialId;
    private String batchNo;
    private String docType;
    private Long docId;
    /** in / out */
    private String direction;
    private BigDecimal qty;
    private LocalDateTime happenedAt;
    private String remark;
}
