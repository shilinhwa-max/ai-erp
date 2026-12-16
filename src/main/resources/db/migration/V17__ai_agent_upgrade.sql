-- V17：真实 AI Agent 授权机制
-- ai_agent_grant  用户级工具授权（开关 / 二次确认 / 金额上限 / 日限额）
-- ai_agent_action Agent 动作审计流水（executed/blocked/queued/failed/rejected）
-- 规则：RBAC（ToolRegistry.requiredPermissions）是能力上限，授权只用于收紧；
--       R2 草稿照旧进入人工确认；R3（requiresHumanApproval）强制进人工确认队列，授权不可放开。

CREATE TABLE ai_agent_grant (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    user_id         BIGINT        NOT NULL COMMENT '授权所属用户',
    tool_name       VARCHAR(64)   NOT NULL COMMENT 'AI 工具名',
    is_allowed      TINYINT       NOT NULL DEFAULT 1 COMMENT '1=允许 Agent 调用 0=禁止',
    require_confirm TINYINT       NOT NULL DEFAULT 0 COMMENT '1=调用必须人工确认',
    max_amount      DECIMAL(18,2) NULL COMMENT '单笔金额上限（按入参 amount/totalAmount/qty*price 判定）',
    daily_limit     INT           NULL COMMENT '每日调用上限（NULL=不限）',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agent_grant_user_tool (user_id, tool_name),
    KEY idx_agent_grant_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI Agent 工具授权';

CREATE TABLE ai_agent_action (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL COMMENT '发起用户',
    conversation_id BIGINT       NULL COMMENT '会话（可空）',
    tool_name       VARCHAR(64)  NOT NULL COMMENT 'AI 工具名',
    risk_level      INT          NOT NULL DEFAULT 0 COMMENT 'R0-R4',
    args_json       JSON         NULL COMMENT '调用入参',
    decision        VARCHAR(16)  NOT NULL COMMENT 'executed/blocked/queued/failed/rejected',
    reason          VARCHAR(255) NULL COMMENT '决策/失败原因',
    result_summary  TEXT         NULL COMMENT '结果摘要（截断）',
    latency_ms      BIGINT       NULL COMMENT '工具执行耗时',
    decided_by      BIGINT       NULL COMMENT '确认/拒绝人',
    decided_at      DATETIME     NULL COMMENT '确认/拒绝时间',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_agent_action_user (user_id, id),
    KEY idx_agent_action_decision (decision, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI Agent 动作审计';
