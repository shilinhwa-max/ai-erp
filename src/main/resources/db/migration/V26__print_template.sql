-- V26 打印模板引擎（FreeMarker 模板 -> HTML -> PDF）
-- 说明：默认模板含 FreeMarker 占位语法，为避免与 Flyway 占位符解析冲突，
-- 本迁移仅建表；默认模板数据由 PrintTemplateSeeder 在应用启动时幂等写入。
CREATE TABLE print_template (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    code        VARCHAR(64)  NOT NULL COMMENT '模板编码（如 PO_STANDARD）',
    name        VARCHAR(120) NOT NULL COMMENT '模板名称',
    biz_type    VARCHAR(32)  NOT NULL COMMENT '业务单据类型：pur_order/sal_order/mfg_order 等',
    paper       VARCHAR(16)  NOT NULL DEFAULT 'A4' COMMENT '纸张 A4/A5/Letter',
    content     MEDIUMTEXT   NOT NULL COMMENT 'FreeMarker HTML 模板',
    is_default  TINYINT      NOT NULL DEFAULT 0 COMMENT '是否该单据类型默认模板',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    remark      VARCHAR(500)          COMMENT '备注',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT       NULL,
    update_by   BIGINT       NULL,
    is_deleted  TINYINT      NOT NULL DEFAULT 0,
    UNIQUE KEY uk_print_tpl_code (code),
    KEY idx_print_tpl_biz (biz_type, is_default)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='打印模板定义';
