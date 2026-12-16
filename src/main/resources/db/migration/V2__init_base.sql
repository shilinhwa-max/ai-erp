-- =====================================================
-- V2: 主数据（计量单位/分类/物料/客户/供应商/仓库/会计科目）
-- =====================================================

CREATE TABLE base_unit (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    code         VARCHAR(32)  NOT NULL COMMENT '单位编码',
    name         VARCHAR(64)  NOT NULL COMMENT '单位名称',
    decimals     TINYINT      NOT NULL DEFAULT 0 COMMENT '数量小数位',
    status       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_unit_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '计量单位';

CREATE TABLE base_category (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    parent_id    BIGINT       NULL COMMENT '上级分类',
    code         VARCHAR(32)  NOT NULL COMMENT '分类编码',
    name         VARCHAR(64)  NOT NULL COMMENT '分类名称',
    type         TINYINT      NOT NULL DEFAULT 1 COMMENT '1物料 2客户 3供应商',
    status       TINYINT      NOT NULL DEFAULT 1,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_code (type, code),
    KEY idx_cat_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '分类树';

CREATE TABLE base_material (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    code          VARCHAR(32)   NOT NULL COMMENT '物料编码',
    name          VARCHAR(128)  NOT NULL COMMENT '物料名称',
    spec          VARCHAR(255)  NULL COMMENT '规格型号',
    unit_id       BIGINT        NULL COMMENT '计量单位',
    category_id   BIGINT        NULL COMMENT '物料分类',
    price         DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '参考售价',
    cost_price    DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '参考成本',
    safety_stock  DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '安全库存',
    status        TINYINT       NOT NULL DEFAULT 1,
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_material_code (code),
    KEY idx_material_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '物料/商品';

CREATE TABLE base_customer (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    code         VARCHAR(32)   NOT NULL COMMENT '客户编码',
    name         VARCHAR(128)  NOT NULL COMMENT '客户名称',
    contact      VARCHAR(64)   NULL COMMENT '联系人',
    phone        VARCHAR(32)   NULL,
    address      VARCHAR(255)  NULL,
    tax_no       VARCHAR(64)   NULL COMMENT '税号',
    email        VARCHAR(64)   NULL,
    credit_limit DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '信用额度',
    credit_days  INT           NOT NULL DEFAULT 0 COMMENT '信用账期(天)',
    category_id  BIGINT        NULL,
    status       TINYINT       NOT NULL DEFAULT 1,
    remark       VARCHAR(255)  NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_customer_code (code),
    KEY idx_customer_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '客户';

CREATE TABLE base_supplier (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    code         VARCHAR(32)   NOT NULL COMMENT '供应商编码',
    name         VARCHAR(128)  NOT NULL COMMENT '供应商名称',
    contact      VARCHAR(64)   NULL,
    phone        VARCHAR(32)   NULL,
    address      VARCHAR(255)  NULL,
    tax_no       VARCHAR(64)   NULL,
    email        VARCHAR(64)   NULL,
    payment_days INT           NOT NULL DEFAULT 0 COMMENT '付款账期(天)',
    category_id  BIGINT        NULL,
    status       TINYINT       NOT NULL DEFAULT 1,
    remark       VARCHAR(255)  NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_supplier_code (code),
    KEY idx_supplier_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '供应商';

CREATE TABLE base_warehouse (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    code         VARCHAR(32)  NOT NULL COMMENT '仓库编码',
    name         VARCHAR(64)  NOT NULL COMMENT '仓库名称',
    org_id       BIGINT       NULL COMMENT '所属组织',
    address      VARCHAR(255) NULL,
    manager      VARCHAR(64)  NULL COMMENT '仓管员',
    status       TINYINT      NOT NULL DEFAULT 1,
    remark       VARCHAR(255) NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_warehouse_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '仓库';

CREATE TABLE base_account (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    parent_id    BIGINT       NULL COMMENT '上级科目',
    code         VARCHAR(32)  NOT NULL COMMENT '科目编码(如1001)',
    name         VARCHAR(64)  NOT NULL COMMENT '科目名称',
    direction    TINYINT      NOT NULL DEFAULT 1 COMMENT '余额方向:1借 2贷',
    account_type TINYINT      NOT NULL DEFAULT 1 COMMENT '1资产 2负债 3权益 4损益',
    is_leaf      TINYINT      NOT NULL DEFAULT 1 COMMENT '是否末级(可记账)',
    status       TINYINT      NOT NULL DEFAULT 1,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_code (code),
    KEY idx_account_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '会计科目';
