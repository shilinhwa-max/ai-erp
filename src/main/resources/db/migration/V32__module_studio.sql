-- V32：模块工作台（Module Studio）
-- 目标：让「任意模块」都能被用户自定义内容并真正落地使用，且导航顺序可由用户自由排版。
-- 1) sys_module_field  模块字段定义（通用台账的表结构，用户可视化增删字段）
-- 2) sys_module_record 通用台账记录（data_json 存字段值，与字段定义解耦）
-- 3) sys_nav_pref      用户级导航偏好（分组/模块排序与隐藏，按用户隔离）
-- 4) sys_user_setting  用户级界面设置（主题、密度、强调色等 key-value）
CREATE TABLE sys_module_field (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    module_code   VARCHAR(64)  NOT NULL COMMENT '模块编码',
    field_key     VARCHAR(64)  NOT NULL COMMENT '字段编码（f_xxxxxxxx）',
    label         VARCHAR(64)  NOT NULL COMMENT '显示名',
    field_type    VARCHAR(16)  NOT NULL DEFAULT 'text' COMMENT 'text|textarea|number|date|datetime|select|bool',
    options_json  VARCHAR(2048) NULL COMMENT 'select 选项 JSON 数组',
    placeholder   VARCHAR(128) NULL COMMENT '输入提示',
    default_value VARCHAR(255) NULL COMMENT '默认值',
    is_required   TINYINT      NOT NULL DEFAULT 0 COMMENT '1=必填',
    is_title      TINYINT      NOT NULL DEFAULT 0 COMMENT '1=主标题字段（列表首列）',
    width         INT          NOT NULL DEFAULT 160 COMMENT '列宽 px',
    sort_no       INT          NOT NULL DEFAULT 0 COMMENT '排序（小者靠前）',
    is_system     TINYINT      NOT NULL DEFAULT 0 COMMENT '1=系统内置字段（不可删除）',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT       NULL,
    update_by     BIGINT       NULL,
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_gmf_module_field (module_code, field_key),
    KEY idx_gmf_module (module_code, is_deleted, sort_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '模块字段定义（通用台账）';

CREATE TABLE sys_module_record (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    module_code VARCHAR(64)  NOT NULL COMMENT '模块编码',
    title       VARCHAR(255) NOT NULL DEFAULT '' COMMENT '记录标题（主标题字段快照）',
    status      VARCHAR(32)  NOT NULL DEFAULT 'open' COMMENT '状态：open/doing/done/closed',
    data_json   TEXT         NULL COMMENT '字段值 JSON（key=field_key）',
    remark      VARCHAR(500) NULL COMMENT '备注',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT       NULL,
    update_by   BIGINT       NULL,
    is_deleted  TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_gmr_module (module_code, is_deleted, id),
    KEY idx_gmr_status (module_code, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '通用台账记录';

CREATE TABLE sys_nav_pref (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    user_id     BIGINT      NOT NULL COMMENT '用户ID',
    item_type   VARCHAR(8)  NOT NULL COMMENT 'group|module',
    item_code   VARCHAR(64) NOT NULL COMMENT '分组或模块编码',
    sort_no     INT         NOT NULL DEFAULT 0 COMMENT '排序（小者靠前）',
    is_hidden   TINYINT     NOT NULL DEFAULT 0 COMMENT '1=该用户隐藏',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_nav_user_item (user_id, item_type, item_code),
    KEY idx_nav_user (user_id, item_type)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户导航偏好（排序与隐藏）';

CREATE TABLE sys_user_setting (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL COMMENT '用户ID',
    setting_key   VARCHAR(64)  NOT NULL COMMENT '设置项：theme/density/accent/nav_auto',
    setting_value VARCHAR(500) NOT NULL DEFAULT '' COMMENT '设置值',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_setting_user_key (user_id, setting_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户界面设置';

-- 权限：模块工作台复用 module:manage（能管理模块者即可设计字段与记录）
-- 导航偏好与主题属于个人设置，登录即可使用，不额外授权。
