-- V31 事件订阅与消费重试（P4b 收尾：事件中心从「只读流水」升级为「可投递、可重试」）
-- 背景：V14 起 biz_event 只提供游标分页读取（EventController GET /api/events），
-- 缺少「订阅 → 投递 → 失败重试 → 死信」的消费闭环（FEATURE_TRACEABILITY 残留未实现项）。
-- 设计：
--   biz_event_subscription 订阅（监听 docType 列表 / '*')，目标地址 HTTP POST JSON；
--   biz_event_delivery    投递记录（status 0 待投递 / 1 成功 / 2 失败待重试 / 3 死信）；
--   重试由 EventDeliveryRetryJob 定时扫描 + 手动重试接口触发，指数退避。
CREATE TABLE biz_event_subscription (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)  NOT NULL COMMENT '订阅编码',
    name         VARCHAR(120) NOT NULL COMMENT '订阅名称',
    event_types  VARCHAR(255) NOT NULL DEFAULT '*' COMMENT '监听的 docType 列表，逗号分隔；* 表示全部',
    target_url   VARCHAR(500) NOT NULL COMMENT '投递目标地址（HTTP POST JSON）',
    secret       VARCHAR(128) NOT NULL DEFAULT '' COMMENT 'HMAC-SHA256 签名密钥（空=不签名，头 X-Event-Signature）',
    max_attempts INT          NOT NULL DEFAULT 5 COMMENT '最大投递次数（含首次），超出进入死信',
    status       TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    remark       VARCHAR(255) NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    UNIQUE KEY uk_sub_code (code),
    KEY idx_sub_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '事件订阅';

CREATE TABLE biz_event_delivery (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT,
    subscription_id   BIGINT        NOT NULL COMMENT '订阅ID',
    subscription_name VARCHAR(120)  NOT NULL COMMENT '订阅名称（冗余，便于审计）',
    event_id          BIGINT        NOT NULL COMMENT 'biz_event.id',
    event_type        VARCHAR(64)   NOT NULL COMMENT 'docType',
    event_action      VARCHAR(64)   NULL COMMENT 'created/posted/...',
    payload           MEDIUMTEXT    NULL COMMENT '投递 JSON（含签名头同文）',
    status            TINYINT       NOT NULL DEFAULT 0 COMMENT '0 待投递 1 成功 2 失败待重试 3 死信',
    attempts          INT           NOT NULL DEFAULT 0 COMMENT '已尝试次数',
    max_attempts      INT           NOT NULL DEFAULT 5 COMMENT '最大尝试次数（快照订阅配置）',
    next_retry_at     DATETIME      NULL COMMENT '下次重试时间（指数退避）',
    last_error        VARCHAR(500)  NULL COMMENT '最近一次错误摘要',
    response_code     INT           NULL COMMENT '最近一次 HTTP 响应码',
    delivered_at      DATETIME      NULL COMMENT '成功投递时间',
    create_time       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by         BIGINT        NULL,
    update_by         BIGINT       NULL,
    is_deleted        TINYINT       NOT NULL DEFAULT 0,
    KEY idx_dlv_due (status, next_retry_at),
    KEY idx_dlv_sub (subscription_id),
    KEY idx_dlv_event (event_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '事件投递记录';

-- 权限回填：event:write（订阅/重试管理）赋予所有既有角色（新角色由 DataInitializer 发放；ADMIN 持 *）。
-- 注意 sys_role 的编码列是 role_code；uk_role_perm 唯一键 + NOT EXISTS 双保险。
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT r.id, 'event:write'
FROM sys_role r
WHERE r.role_code = 'OPERATOR'
  AND NOT EXISTS (
    SELECT 1 FROM sys_role_perm x WHERE x.role_id = r.id AND x.perm_code = 'event:write'
);
