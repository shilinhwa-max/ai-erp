package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** BOM 明细（子件） */
@Getter
@Setter
@TableName("mfg_bom_item")
public class MfgBomItemEntity extends BaseEntity {

    private Long bomId;
    private Integer lineNo;
    private Long componentId;
    /** 每 1 基准产出的用量 */
    private BigDecimal qtyPer;
    /** 损耗率 % */
    private BigDecimal lossRate;
    private String remark;
}
