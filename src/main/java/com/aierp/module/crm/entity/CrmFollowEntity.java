package com.aierp.module.crm.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** CRM 跟进记录 */
@Getter
@Setter
@TableName("crm_follow")
public class CrmFollowEntity extends BaseEntity {

    private Long customerId;
    private Long oppId;
    private LocalDateTime followTime;
    /** call / visit / email / wechat / other */
    private String followType;
    private String content;
    private String nextAction;
    private LocalDate nextDate;
}
