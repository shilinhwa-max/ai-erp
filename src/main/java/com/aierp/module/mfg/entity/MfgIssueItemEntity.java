package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 领料/退料明细 */
@Getter
@Setter
@TableName("mfg_issue_item")
public class MfgIssueItemEntity extends BaseEntity {

    private Long issueId;
    private Integer lineNo;
    private Long materialId;
    private BigDecimal qty;
    private String batchNo;
    private BigDecimal unitCost;
    private BigDecimal amount;
}
