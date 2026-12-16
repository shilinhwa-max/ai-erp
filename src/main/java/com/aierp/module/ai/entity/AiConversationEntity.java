package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("ai_conversation")
public class AiConversationEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String scenarioCode;
    private String title;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private Integer isDeleted;
}
