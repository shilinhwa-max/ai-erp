package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * AI Agent 动作审计（V17）：每次工具调用一条流水，
 * decision ∈ executed/blocked/queued/failed/rejected。
 */
@Getter
@Setter
@TableName("ai_agent_action")
public class AiAgentActionEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long conversationId;
    private String toolName;
    private Integer riskLevel;
    private String argsJson;
    private String decision;
    private String reason;
    private String resultSummary;
    private Long latencyMs;
    private Long decidedBy;
    private LocalDateTime decidedAt;
    private LocalDateTime createdAt;
}
