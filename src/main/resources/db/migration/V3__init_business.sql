-- =====================================================
-- V3: 业务内核（采购/销售订单、出入库、现存量、流水、业务事件、序列）
-- =====================================================

CREATE TABLE pur_order (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)   NOT NULL COMMENT '单号 PO-YYYYMMDD-XXXX',
    supplier_id   BIGINT        NOT NULL COMMENT '供应商',
    warehouse_id  BIGINT        NOT NULL COMMENT '收货仓库',
    order_date    DATE          NOT NULL COMMENT '下单日期',
    expect_date   DATE          NULL COMMENT '期望到货日',
    total_amount  DECIMAL(18,2) NOT NULL DEFAULT 0,
    status        VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/submitted/approved/closed',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pur_doc_no (doc_no),
    KEY idx_pur_supplier (supplier_id),
    KEY idx_pur_status (status),
    KEY idx_pur_date (order_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购订单';

CREATE TABLE pur_order_item (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    order_id      BIGINT        NOT NULL,
    line_no       INT           NOT NULL COMMENT '行号',
    material_id   BIGINT        NOT NULL,
    qty           DECIMAL(18,4) NOT NULL COMMENT '采购数量',
    price         DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '含税单价',
    amount        DECIMAL(18,2) NOT NULL DEFAULT 0,
    qty_received  DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '已入库量',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_pur_item_order (order_id),
    KEY idx_pur_item_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购订单明细';

CREATE TABLE pur_receipt (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)  NOT NULL COMMENT '单号 PR-YYYYMMDD-XXXX',
    order_id      BIGINT       NOT NULL COMMENT '采购订单',
    supplier_id   BIGINT       NOT NULL,
    warehouse_id  BIGINT       NOT NULL,
    receipt_date  DATE         NOT NULL COMMENT '入库日期',
    status        VARCHAR(16)  NOT NULL DEFAULT 'draft' COMMENT 'draft/approved/posted',
    remark        VARCHAR(255) NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT       NULL,
    update_by     BIGINT       NULL,
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pur_receipt_no (doc_no),
    KEY idx_pur_receipt_order (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购入库单';

CREATE TABLE pur_receipt_item (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    receipt_id    BIGINT        NOT NULL,
    order_item_id BIGINT        NOT NULL,
    material_id   BIGINT        NOT NULL,
    qty           DECIMAL(18,4) NOT NULL COMMENT '实收数量',
    price         DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '入库单价(成本)',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_pur_receipt_item_receipt (receipt_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购入库明细';

CREATE TABLE sal_order (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)   NOT NULL COMMENT '单号 SO-YYYYMMDD-XXXX',
    customer_id   BIGINT        NOT NULL COMMENT '客户',
    warehouse_id  BIGINT        NOT NULL COMMENT '发货仓库',
    order_date    DATE          NOT NULL COMMENT '下单日期',
    expect_date   DATE          NULL COMMENT '承诺交货日',
    total_amount  DECIMAL(18,2) NOT NULL DEFAULT 0,
    status        VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/submitted/approved/closed',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sal_doc_no (doc_no),
    KEY idx_sal_customer (customer_id),
    KEY idx_sal_status (status),
    KEY idx_sal_date (order_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '销售订单';

CREATE TABLE sal_order_item (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    order_id       BIGINT        NOT NULL,
    line_no        INT           NOT NULL COMMENT '行号',
    material_id    BIGINT        NOT NULL,
    qty            DECIMAL(18,4) NOT NULL COMMENT '销售数量',
    price          DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '销售单价',
    amount         DECIMAL(18,2) NOT NULL DEFAULT 0,
    qty_delivered  DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '已出库量',
    remark         VARCHAR(255)  NULL,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT        NULL,
    update_by      BIGINT        NULL,
    is_deleted     TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_sal_item_order (order_id),
    KEY idx_sal_item_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '销售订单明细';

CREATE TABLE sal_delivery (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    doc_no        VARCHAR(32)  NOT NULL COMMENT '单号 SD-YYYYMMDD-XXXX',
    order_id      BIGINT       NOT NULL COMMENT '销售订单',
    customer_id   BIGINT       NOT NULL,
    warehouse_id  BIGINT       NOT NULL,
    delivery_date DATE         NOT NULL COMMENT '出库日期',
    status        VARCHAR(16)  NOT NULL DEFAULT 'draft' COMMENT 'draft/approved/posted',
    remark        VARCHAR(255) NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT       NULL,
    update_by     BIGINT       NULL,
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sal_delivery_no (doc_no),
    KEY idx_sal_delivery_order (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '销售出库单';

CREATE TABLE sal_delivery_item (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    delivery_id   BIGINT        NOT NULL,
    order_item_id BIGINT        NOT NULL,
    material_id   BIGINT        NOT NULL,
    qty           DECIMAL(18,4) NOT NULL COMMENT '出库数量',
    price         DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '销售单价(收入)',
    unit_cost     DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '出库成本单价(移动平均)',
    total_cost    DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '出库成本额',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_sal_delivery_item_delivery (delivery_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '销售出库明细';

CREATE TABLE inv_stock (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    warehouse_id  BIGINT        NOT NULL,
    material_id   BIGINT        NOT NULL,
    qty           DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '现存量',
    avg_cost      DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '移动平均成本',
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_stock_wh_mat (warehouse_id, material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '现存量';

CREATE TABLE inv_movement (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    doc_type      VARCHAR(16)   NOT NULL COMMENT 'receipt/delivery',
    doc_id        BIGINT        NOT NULL COMMENT '来源单据',
    direction     TINYINT       NOT NULL COMMENT '1入 2出',
    warehouse_id  BIGINT        NOT NULL,
    material_id   BIGINT        NOT NULL,
    qty           DECIMAL(18,4) NOT NULL,
    unit_cost     DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '成本单价',
    total_cost    DECIMAL(18,2) NOT NULL DEFAULT 0,
    moved_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    PRIMARY KEY (id),
    KEY idx_move_doc (doc_type, doc_id),
    KEY idx_move_wh_mat (warehouse_id, material_id),
    KEY idx_move_time (moved_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '出入库流水';

CREATE TABLE biz_event (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    module       VARCHAR(32)  NOT NULL COMMENT 'purchase/sales/inventory/finance/system',
    doc_type     VARCHAR(32)  NOT NULL COMMENT 'order/receipt/delivery/...',
    doc_id       BIGINT       NOT NULL,
    action       VARCHAR(32)  NOT NULL COMMENT 'created/submitted/approved/posted/closed/stock_changed',
    summary      VARCHAR(255) NOT NULL COMMENT '人类可读摘要',
    payload      TEXT         NULL COMMENT 'JSON快照',
    occurred_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_event_module (module),
    KEY idx_event_doc (doc_type, doc_id),
    KEY idx_event_time (occurred_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '业务事件(outbox)';

CREATE TABLE sys_seq (
    seq_name VARCHAR(32) NOT NULL COMMENT '序列名如 pur_order:20261012',
    next_val INT         NOT NULL DEFAULT 1,
    PRIMARY KEY (seq_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '单据号序列';
