CREATE TABLE ai_conversation (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    scenario_code VARCHAR(64)           DEFAULT NULL,
    title         VARCHAR(200)          DEFAULT NULL,
    started_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ended_at      DATETIME              DEFAULT NULL,
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    KEY idx_ai_conv_user (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI会话';

CREATE TABLE ai_message (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT       NOT NULL,
    role            VARCHAR(16)  NOT NULL COMMENT 'user/assistant/tool',
    content         TEXT                  DEFAULT NULL,
    tool_calls      JSON                  DEFAULT NULL,
    evidence        JSON                  DEFAULT NULL,
    tokens_in       INT          NOT NULL DEFAULT 0,
    tokens_out      INT          NOT NULL DEFAULT 0,
    model           VARCHAR(64)           DEFAULT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'success' COMMENT 'success/failed',
    error_detail    VARCHAR(500)          DEFAULT NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_ai_msg_conv (conversation_id),
    CONSTRAINT fk_ai_msg_conv FOREIGN KEY (conversation_id) REFERENCES ai_conversation (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI消息留痕';

CREATE TABLE ai_task (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT                DEFAULT NULL,
    tool_name       VARCHAR(64)  NOT NULL,
    params          JSON         NOT NULL,
    result_doc      JSON                  DEFAULT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'draft' COMMENT 'draft/confirmed/executed/failed',
    idempotency_key VARCHAR(128) NOT NULL,
    created_by      BIGINT                DEFAULT NULL,
    confirmed_by    BIGINT                DEFAULT NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_ai_task_idem (idempotency_key),
    KEY idx_ai_task_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='AI草稿任务';
