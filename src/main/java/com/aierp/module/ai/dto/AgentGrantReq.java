package com.aierp.module.ai.dto;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Agent 工具授权更新请求：只做收紧（RBAC 是能力上限）。
 */
@Getter
@Setter
public class AgentGrantReq {

    private Boolean allowed;
    private Boolean requireConfirm;
    private BigDecimal maxAmount;
    private Integer dailyLimit;
}
