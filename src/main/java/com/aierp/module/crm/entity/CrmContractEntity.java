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

/** CRM 合同 */
@Getter
@Setter
@TableName("crm_contract")
public class CrmContractEntity extends BaseEntity {

    private String contractNo;
    private Long customerId;
    private Long oppId;
    private String name;
    private LocalDate signDate;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal amount;
    private BigDecimal taxRate;
    /** draft / active / completed / terminated */
    private String status;
    private String remark;

    @JsonIgnore
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;
}
