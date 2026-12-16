-- V10：用户自定义表格视图偏好（用户视角 P0）
-- 每个用户对每个表格可保存多份视图（列显示/顺序/宽度/密度/每页条数），
-- 其中一份标记为默认（is_default=1），未保存时回退服务端列注册表默认。
-- config_json 存视图配置，列注册表新增列时可前向合并，无需改表。
-- 个人偏好为低价值数据：不做逻辑删除（硬删除，避免与唯一键冲突）。
CREATE TABLE sys_view_pref (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL COMMENT '用户',
    table_key   VARCHAR(64)  NOT NULL COMMENT '表格编码，如 sale_order',
    name        VARCHAR(64)  NOT NULL COMMENT '视图名（保留名：默认视图）',
    config_json TEXT         NOT NULL COMMENT '视图配置 JSON（columns/density/pageSize）',
    is_default  TINYINT      NOT NULL DEFAULT 0 COMMENT '1=当前生效视图',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_view_user_table_name (user_id, table_key, name),
    KEY idx_view_user_table (user_id, table_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户表格视图偏好';

-- 为既有角色补齐界面视图个性化权限（新角色由 DataInitializer 发放；ADMIN 持 *）
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT r.id, 'viewpref:use'
FROM sys_role r
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_perm x WHERE x.role_id = r.id AND x.perm_code = 'viewpref:use'
);
