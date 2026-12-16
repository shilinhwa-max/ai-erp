-- V7：统一幂等记录（R-09 / 任务 B07 / 流程文件 §5 步骤 2.2）
-- 同一 (user, operation, key) 唯一；请求内容哈希不同则拒绝复用；
-- status: processing / succeeded / failed；response_body 用于成功重放。
CREATE TABLE idempotency_record (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    user_id         BIGINT        NOT NULL DEFAULT 0,
    operation       VARCHAR(64)   NOT NULL COMMENT '业务操作编码，如 finance.receipt.create',
    idempotency_key VARCHAR(128)  NOT NULL COMMENT '客户端 X-Idempotency-Key',
    request_hash    VARCHAR(64)   NOT NULL COMMENT 'SHA-256(操作+用户+参数)',
    status          VARCHAR(16)   NOT NULL DEFAULT 'processing' COMMENT 'processing/succeeded/failed',
    response_body   TEXT          NULL COMMENT '成功响应 JSON（<=8KB，用于重放）',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_idem_user_op_key (user_id, operation, idempotency_key),
    KEY idx_idem_created (created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '幂等记录';
