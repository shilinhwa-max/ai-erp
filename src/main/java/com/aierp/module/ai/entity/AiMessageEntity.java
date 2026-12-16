package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("ai_message")
public class AiMessageEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long conversationId;
    private String role;
    private String content;
    private String toolCalls;
    private String evidence;
    private Integer tokensIn;
    private Integer tokensOut;
    private String model;
    private String status;
    private String errorDetail;
    /** D02：模型调用延迟（会话级累计，毫秒） */
    private Long latencyMs;
    private LocalDateTime createdAt;
}
