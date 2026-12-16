-- =====================================================
-- V6: 安全基线（A04/A05）
-- sys_user 增加首次登录强制改密标记
-- =====================================================

ALTER TABLE sys_user
    ADD COLUMN must_change_password TINYINT NOT NULL DEFAULT 0
        COMMENT '1=首次登录必须改密，改密后置0' AFTER status;

-- 存量用户（已由旧版本创建）不强制改密，避免升级后锁死
UPDATE sys_user SET must_change_password = 0 WHERE must_change_password = 1;