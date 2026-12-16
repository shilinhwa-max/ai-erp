package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.Map;

/** BOM 表头 */
@Getter
@Setter
@TableName("mfg_bom")
public class MfgBomEntity extends BaseEntity {

    private String bomNo;
    private Long materialId;
    private String version;
    private BigDecimal baseQty;
    /** draft / enabled / disabled */
    private String status;
    private String remark;

    @JsonIgnore
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;
}
