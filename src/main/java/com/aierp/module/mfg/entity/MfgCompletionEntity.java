package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** 生产完工入库单 */
@Getter
@Setter
@TableName("mfg_completion")
public class MfgCompletionEntity extends BaseEntity {

    private String docNo;
    private Long orderId;
    private Long warehouseId;
    private LocalDate completionDate;
    private BigDecimal qty;
    private BigDecimal unitCost;
    private BigDecimal amount;
    private String status;
    private String remark;

    @JsonIgnore
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;
}
