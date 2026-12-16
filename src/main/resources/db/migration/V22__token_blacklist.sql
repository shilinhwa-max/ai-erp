CREATE TABLE sys_token_blacklist (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    jti         VARCHAR(64)  NOT NULL COMMENT 'JWT ID',
    expire_at   DATETIME     NOT NULL COMMENT '令牌过期时间',
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '加入黑名单时间',
    UNIQUE KEY uk_jti (jti),
    KEY idx_expire_at (expire_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Token 黑名单（吊销表）';

-- 给 OPERATOR 补充 system:read/write 权限（用于查看/操作黑名单相关）
-- 已在 V21 补全 hr:*，此处如需新增权限可补充；Token 吊销属于公共能力，复用现有 system 权限即可
