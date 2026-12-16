package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.Map;

/** 生产领料/退料单 */
@Getter
@Setter
@TableName("mfg_issue")
public class MfgIssueEntity extends BaseEntity {

    private String docNo;
    private Long orderId;
    /** issue 领料 / return 退料 */
    private String issueType;
    private Long warehouseId;
    private LocalDate issueDate;
    private String status;
    private String remark;

    @JsonIgnore
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;
}
