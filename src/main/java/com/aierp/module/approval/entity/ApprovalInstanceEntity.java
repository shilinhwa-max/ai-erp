package com.aierp.module.approval.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("approval_instance")
public class ApprovalInstanceEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long processId;
    private String bizType;
    private Long bizId;
    private String status;
    private Integer currentStepNo;
    private Long applicantId;
    private String comment;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
}
