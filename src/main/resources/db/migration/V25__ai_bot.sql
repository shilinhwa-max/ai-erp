-- 数字员工中心（V25）

CREATE TABLE ai_bot (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    code          VARCHAR(64)  NOT NULL COMMENT '编码',
    name          VARCHAR(120) NOT NULL COMMENT '名称',
    description   VARCHAR(500)          COMMENT '描述',
    schedule_cron VARCHAR(64)           COMMENT '定时表达式（空表示仅手动触发）',
    enabled       TINYINT      NOT NULL DEFAULT 1 COMMENT '0=停用 1=启用',
    config_json   JSON                  COMMENT '配置参数',
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数字员工 Bot';

CREATE TABLE ai_bot_execution (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    bot_id     BIGINT       NOT NULL COMMENT 'Bot ID',
    status     VARCHAR(16)  NOT NULL DEFAULT 'running' COMMENT 'running/success/failed',
    result     TEXT                  COMMENT '执行结果/日志',
    error      TEXT                  COMMENT '错误信息',
    started_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    ended_at   DATETIME              COMMENT '结束时间',
    KEY idx_bot (bot_id),
    KEY idx_started (started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数字员工执行记录';
