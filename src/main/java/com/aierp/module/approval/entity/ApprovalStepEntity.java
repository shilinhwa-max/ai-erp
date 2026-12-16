package com.aierp.module.approval.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("approval_step")
public class ApprovalStepEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long processId;
    private Integer stepNo;
    private String name;
    private String approverType;
    private String approverRole;
    private Long approverId;
    private String nodeType;
    private LocalDateTime createdAt;
}
