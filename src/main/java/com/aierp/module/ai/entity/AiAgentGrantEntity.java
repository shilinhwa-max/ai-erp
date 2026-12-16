package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * AI Agent 工具授权（V17）：RBAC 定能力上限，本表只做收紧——
 * 禁用工具 / 二次确认 / 单笔金额上限 / 每日调用限额。
 */
@Getter
@Setter
@TableName("ai_agent_grant")
public class AiAgentGrantEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String toolName;
    private Integer isAllowed;
    private Integer requireConfirm;
    private BigDecimal maxAmount;
    private Integer dailyLimit;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
