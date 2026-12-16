package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ai_bot_execution")
public class AiBotExecutionEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long botId;
    private String status;
    private String result;
    private String error;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
}
