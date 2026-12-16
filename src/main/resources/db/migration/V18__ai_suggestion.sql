-- V18：贾维斯主动建议引擎（Phase D1）
-- ai_suggestion 主动经营建议（规则引擎每日扫描：安全库存/交付风险/应收超期/应付到期/呆滞库存）
-- dedup_key = type + ':' + 扫描日期，同日重复扫描幂等去重（唯一键保护并发）。

CREATE TABLE ai_suggestion (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    type          VARCHAR(40)  NOT NULL COMMENT 'stock_alert/delivery_risk/ar_overdue/ap_due/slow_moving',
    severity      VARCHAR(16)  NOT NULL DEFAULT 'info' COMMENT 'info/warn/critical',
    title         VARCHAR(255) NOT NULL,
    content       TEXT         NULL COMMENT '建议正文（人读）',
    evidence_json JSON         NULL COMMENT '证据（计数/明细摘要）',
    dedup_key     VARCHAR(160) NOT NULL COMMENT 'type:yyyy-MM-dd，同日去重',
    status        VARCHAR(16)  NOT NULL DEFAULT 'new' COMMENT 'new/read/dismissed',
    source        VARCHAR(16)  NOT NULL DEFAULT 'rule' COMMENT 'rule/llm',
    push_channel  VARCHAR(32)  NULL COMMENT '推送渠道（wecom 等）',
    pushed_at     DATETIME     NULL COMMENT '最近推送时间',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_suggestion_dedup (dedup_key),
    KEY idx_suggestion_status (status, id),
    KEY idx_suggestion_type (type, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI 主动经营建议';
