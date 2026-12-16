package com.aierp.module.approval.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("approval_task")
public class ApprovalTaskEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long stepId;
    private Long assigneeId;
    private String status;
    private String comment;
    private LocalDateTime createdAt;
    private LocalDateTime completedAt;
}
