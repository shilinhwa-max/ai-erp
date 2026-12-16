CREATE TABLE sys_notification (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    user_id     BIGINT       NOT NULL COMMENT '接收用户 ID（0 表示广播给全部）',
    type        VARCHAR(32)  NOT NULL COMMENT '类型：system/alert/ar_overdue/ap_due/stock_alert/delivery_risk/slow_moving/mfg_delay/hr_birthday',
    title       VARCHAR(255) NOT NULL COMMENT '标题',
    content     TEXT                  COMMENT '正文',
    link        VARCHAR(512)          COMMENT '跳转链接（相对路径，如 /console.html#pane-mfg）',
    status      VARCHAR(16)  NOT NULL DEFAULT 'unread' COMMENT 'unread / read',
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    read_at     DATETIME              COMMENT '阅读时间',
    KEY idx_user_status (user_id, status),
    KEY idx_type_created (type, created_at),
    KEY idx_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='消息与预警中心';
