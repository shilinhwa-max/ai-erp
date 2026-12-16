-- =====================================================
-- V13: 财务闭环（总账凭证 + 发票台账 + 订单价税分离 + 标准科目种子）
-- 凭证：手工录入借贷分录，过账后进入试算平衡/利润表/资产负债表。
-- 发票：采购/销售发票台账（登记制）；订单增加价税分离字段。
-- =====================================================

CREATE TABLE fin_voucher (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no       VARCHAR(32)   NOT NULL COMMENT '单号 VO-YYYYMMDD-XXXX',
    voucher_date DATE          NOT NULL COMMENT '凭证日期',
    period       VARCHAR(7)    NOT NULL COMMENT '会计期间 YYYY-MM',
    status       VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    source_type  VARCHAR(16)   NOT NULL DEFAULT 'manual' COMMENT 'manual/invoice',
    remark       VARCHAR(255)  NULL,
    total_debit  DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '借方合计',
    total_credit DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '贷方合计',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fin_vo_doc_no (doc_no),
    KEY idx_fin_vo_period (period),
    KEY idx_fin_vo_date (voucher_date),
    KEY idx_fin_vo_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '记账凭证';

CREATE TABLE fin_voucher_entry (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    voucher_id  BIGINT        NOT NULL,
    line_no     INT           NOT NULL,
    account_id  BIGINT        NOT NULL,
    summary     VARCHAR(200)  NULL,
    debit       DECIMAL(18,2) NOT NULL DEFAULT 0,
    credit      DECIMAL(18,2) NOT NULL DEFAULT 0,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_fin_ve_voucher (voucher_id),
    KEY idx_fin_ve_account (account_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '凭证分录';

CREATE TABLE fin_invoice (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)   NOT NULL COMMENT '单号 IV-YYYYMMDD-XXXX',
    invoice_type  VARCHAR(16)   NOT NULL COMMENT 'purchase/sales',
    invoice_no    VARCHAR(64)   NULL COMMENT '税务发票号码',
    invoice_date  DATE          NOT NULL,
    partner_id    BIGINT        NOT NULL COMMENT '客户(销)/供应商(进)',
    net_amount    DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '不含税金额',
    tax_rate      DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '税率%',
    tax_amount    DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '税额',
    total_amount  DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '价税合计',
    source_type   VARCHAR(16)   NOT NULL DEFAULT 'manual',
    source_doc_id BIGINT        NULL,
    status        VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/registered/void',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fin_iv_doc_no (doc_no),
    KEY idx_fin_iv_type (invoice_type),
    KEY idx_fin_iv_partner (partner_id),
    KEY idx_fin_iv_date (invoice_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '发票台账';

ALTER TABLE sal_order
    ADD COLUMN tax_rate   DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '税率%',
    ADD COLUMN tax_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '税额',
    ADD COLUMN net_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '不含税金额';

ALTER TABLE pur_order
    ADD COLUMN tax_rate   DECIMAL(5,2)  NOT NULL DEFAULT 0 COMMENT '税率%',
    ADD COLUMN tax_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '税额',
    ADD COLUMN net_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '不含税金额';

-- 标准科目种子（INSERT IGNORE：与已有 code 冲突时跳过）
INSERT IGNORE INTO base_account (parent_id, code, name, direction, account_type, is_leaf, status) VALUES
(NULL, '1001', '库存现金',     1, 1, 1, 1),
(NULL, '1002', '银行存款',     1, 1, 1, 1),
(NULL, '1122', '应收账款',     1, 1, 1, 1),
(NULL, '1123', '预付账款',     1, 1, 1, 1),
(NULL, '1405', '库存商品',     1, 1, 1, 1),
(NULL, '1601', '固定资产',     1, 1, 1, 1),
(NULL, '2001', '短期借款',     2, 2, 1, 1),
(NULL, '2202', '应付账款',     2, 2, 1, 1),
(NULL, '2203', '预收账款',     2, 2, 1, 1),
(NULL, '2211', '应付职工薪酬', 2, 2, 1, 1),
(NULL, '2221', '应交税费',     2, 2, 1, 1),
(NULL, '3001', '实收资本',     2, 3, 1, 1),
(NULL, '3103', '本年利润',     2, 3, 1, 1),
(NULL, '3104', '利润分配',     2, 3, 1, 1),
(NULL, '6001', '主营业务收入', 2, 4, 1, 1),
(NULL, '6051', '其他业务收入', 2, 4, 1, 1),
(NULL, '6401', '主营业务成本', 1, 4, 1, 1),
(NULL, '6601', '销售费用',     1, 4, 1, 1),
(NULL, '6602', '管理费用',     1, 4, 1, 1),
(NULL, '6603', '财务费用',     1, 4, 1, 1),
(NULL, '6801', '所得税费用',   1, 4, 1, 1);
