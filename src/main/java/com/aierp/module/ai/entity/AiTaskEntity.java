package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("ai_task")
public class AiTaskEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long conversationId;
    private String toolName;
    private String params;
    private String resultDoc;
    private String status;
    private String idempotencyKey;
    private Long createdBy;
    private Long confirmedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
