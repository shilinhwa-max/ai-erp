-- =====================================================
-- V5: 财务（应收/应付 + 收款/付款核销）
-- 应收/应付由出入库过账自动生成；收付款人工创建，过账时核销。
-- =====================================================

CREATE TABLE fin_receivable (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no         VARCHAR(32)   NOT NULL COMMENT '单号 AR-YYYYMMDD-XXXX',
    customer_id    BIGINT        NOT NULL,
    source_type    VARCHAR(16)   NOT NULL DEFAULT 'delivery' COMMENT '来源类型',
    source_doc_id  BIGINT        NOT NULL COMMENT '来源单据(出库单)',
    amount         DECIMAL(18,2) NOT NULL COMMENT '应收金额',
    settled_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '已核销金额',
    due_date       DATE          NULL COMMENT '到期日=出库日+客户账期',
    status         VARCHAR(16)   NOT NULL DEFAULT 'open' COMMENT 'open/partial/settled/closed',
    remark         VARCHAR(255)  NULL,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT        NULL,
    update_by      BIGINT        NULL,
    is_deleted     TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fin_ar_doc_no (doc_no),
    KEY idx_fin_ar_customer (customer_id),
    KEY idx_fin_ar_status (status),
    KEY idx_fin_ar_due (due_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '应收单';

CREATE TABLE fin_receipt (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)   NOT NULL COMMENT '单号 RC-YYYYMMDD-XXXX',
    customer_id   BIGINT        NOT NULL,
    amount        DECIMAL(18,2) NOT NULL COMMENT '收款金额',
    received_date DATE          NOT NULL COMMENT '收款日期',
    bank          VARCHAR(64)   NULL COMMENT '收款银行/渠道',
    status        VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/approved/posted/closed',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fin_receipt_no (doc_no),
    KEY idx_fin_receipt_customer (customer_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '收款单';

CREATE TABLE fin_receipt_item (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    receipt_id   BIGINT        NOT NULL,
    receivable_id BIGINT       NOT NULL COMMENT '核销的应收单',
    amount       DECIMAL(18,2) NOT NULL COMMENT '本次核销金额',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_fin_ri_receipt (receipt_id),
    KEY idx_fin_ri_receivable (receivable_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '收款核销明细';

CREATE TABLE fin_payable (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no         VARCHAR(32)   NOT NULL COMMENT '单号 AP-YYYYMMDD-XXXX',
    supplier_id    BIGINT        NOT NULL,
    source_type    VARCHAR(16)   NOT NULL DEFAULT 'receipt' COMMENT '来源类型',
    source_doc_id  BIGINT        NOT NULL COMMENT '来源单据(入库单)',
    amount         DECIMAL(18,2) NOT NULL COMMENT '应付金额',
    settled_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '已核销金额',
    due_date       DATE          NULL COMMENT '到期日=入库日+供应商账期',
    status         VARCHAR(16)   NOT NULL DEFAULT 'open' COMMENT 'open/partial/settled/closed',
    remark         VARCHAR(255)  NULL,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT        NULL,
    update_by      BIGINT        NULL,
    is_deleted     TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fin_ap_doc_no (doc_no),
    KEY idx_fin_ap_supplier (supplier_id),
    KEY idx_fin_ap_status (status),
    KEY idx_fin_ap_due (due_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '应付单';

CREATE TABLE fin_payment (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)   NOT NULL COMMENT '单号 PY-YYYYMMDD-XXXX',
    supplier_id   BIGINT        NOT NULL,
    amount        DECIMAL(18,2) NOT NULL COMMENT '付款金额',
    paid_date     DATE          NOT NULL COMMENT '付款日期',
    bank          VARCHAR(64)   NULL COMMENT '付款银行/渠道',
    status        VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/approved/posted/closed',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fin_payment_no (doc_no),
    KEY idx_fin_payment_supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '付款单';

CREATE TABLE fin_payment_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    payment_id  BIGINT        NOT NULL,
    payable_id  BIGINT        NOT NULL COMMENT '核销的应付单',
    amount      DECIMAL(18,2) NOT NULL COMMENT '本次核销金额',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_fin_pi_payment (payment_id),
    KEY idx_fin_pi_payable (payable_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '付款核销明细';
