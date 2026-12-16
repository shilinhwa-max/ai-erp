-- V11：用户自定义列（列不够时可添加列）
-- 表头自定义增强：业务表可扩展自定义列（文本/数字/日期/是否/下拉选择），
-- 元数据入 sys_custom_field；业务数据落入各业务表 ext_json（JSON 对象，key=field_key）。
-- 权限复用 viewpref:use（可自定义视图者即可添加列）；删除列=逻辑删除元数据，历史 ext_json 值保留不再展示。
CREATE TABLE sys_custom_field (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    table_key     VARCHAR(64)   NOT NULL COMMENT '表格编码，如 sale_order',
    field_key     VARCHAR(64)   NOT NULL COMMENT '字段编码（cf_xxxxxxxx）',
    label         VARCHAR(64)   NOT NULL COMMENT '列名（显示名）',
    field_type    VARCHAR(16)   NOT NULL COMMENT 'text|number|date|bool|select',
    options_json  VARCHAR(2048) NULL COMMENT 'select 选项 JSON 数组',
    is_required   TINYINT       NOT NULL DEFAULT 0 COMMENT '1=录入必填',
    default_value VARCHAR(255)  NULL COMMENT '新建单据默认值',
    sort_no       INT           NOT NULL DEFAULT 0 COMMENT '排序号（小者靠前）',
    is_enabled    TINYINT       NOT NULL DEFAULT 1 COMMENT '1=启用',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cf_table_field (table_key, field_key),
    KEY idx_cf_table (table_key, is_deleted, sort_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户自定义字段（自定义列）';

ALTER TABLE sal_order ADD COLUMN ext_json TEXT NULL COMMENT '自定义字段值 JSON（key=field_key）';
ALTER TABLE pur_order ADD COLUMN ext_json TEXT NULL COMMENT '自定义字段值 JSON（key=field_key）';
