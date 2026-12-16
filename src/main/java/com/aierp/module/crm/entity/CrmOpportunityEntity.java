package com.aierp.module.crm.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/** CRM 商机 */
@Getter
@Setter
@TableName("crm_opportunity")
public class CrmOpportunityEntity extends BaseEntity {

    private String oppNo;
    private Long customerId;
    private String name;
    /** new / qualify / proposal / negotiation / won / lost */
    private String stage;
    private BigDecimal estAmount;
    private Integer winRate;
    private Long ownerId;
    private LocalDate expectedCloseDate;
    private String source;
    private String remark;

    @JsonIgnore
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;
}
