-- =====================================================
-- V14: 库存与供应链深化（调拨 / 盘点 / 销退 / 购退 / 安全库存 / 批次）
-- 调拨：源仓出库→目标仓入库，成本按源仓移动平均结转；
-- 盘点：建单快照账面数，过账按差异调整（盘盈按当前移动平均入库）；
-- 退货：销退入库 / 购退出库，成本按当前移动平均（不追溯原单成本）；
-- 批次：登记在单据与流水上，库存仍按「仓库+物料」汇总（不拆库存行）。
-- =====================================================

CREATE TABLE inv_transfer (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no            VARCHAR(32)   NOT NULL COMMENT '单号 TR-YYYYMMDD-XXXX',
    from_warehouse_id BIGINT        NOT NULL COMMENT '调出仓',
    to_warehouse_id   BIGINT        NOT NULL COMMENT '调入仓',
    transfer_date     DATE          NOT NULL,
    status            VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    remark            VARCHAR(255)  NULL,
    ext_json          TEXT          NULL COMMENT '自定义字段值',
    create_time       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by         BIGINT        NULL,
    update_by         BIGINT        NULL,
    is_deleted        TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_inv_tr_doc_no (doc_no),
    KEY idx_inv_tr_date (transfer_date),
    KEY idx_inv_tr_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '库存调拨单';

CREATE TABLE inv_transfer_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    transfer_id BIGINT        NOT NULL,
    line_no     INT           NOT NULL,
    material_id BIGINT        NOT NULL,
    qty         DECIMAL(18,4) NOT NULL,
    batch_no    VARCHAR(64)   NULL COMMENT '批次号（可选）',
    unit_cost   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '过账时写入源仓成本单价',
    amount      DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '成本金额',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_inv_ti_transfer (transfer_id),
    KEY idx_inv_ti_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '调拨单明细';

CREATE TABLE inv_stocktake (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no          VARCHAR(32)   NOT NULL COMMENT '单号 ST-YYYYMMDD-XXXX',
    warehouse_id    BIGINT        NOT NULL,
    stocktake_date  DATE          NOT NULL,
    status          VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    remark          VARCHAR(255)  NULL,
    ext_json        TEXT          NULL COMMENT '自定义字段值',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by       BIGINT        NULL,
    update_by       BIGINT        NULL,
    is_deleted      TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_inv_st_doc_no (doc_no),
    KEY idx_inv_st_date (stocktake_date),
    KEY idx_inv_st_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '库存盘点单';

CREATE TABLE inv_stocktake_item (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    stocktake_id BIGINT        NOT NULL,
    line_no      INT           NOT NULL,
    material_id  BIGINT        NOT NULL,
    book_qty     DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '建单时账面快照',
    actual_qty   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '实盘数量',
    diff_qty     DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '过账时写入：实盘 - 账面',
    batch_no     VARCHAR(64)   NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_inv_si_stocktake (stocktake_id),
    KEY idx_inv_si_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '盘点单明细';

CREATE TABLE sal_return (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no       VARCHAR(32)   NOT NULL COMMENT '单号 SR-YYYYMMDD-XXXX',
    customer_id  BIGINT        NOT NULL,
    warehouse_id BIGINT        NOT NULL COMMENT '退回入库仓',
    return_date  DATE          NOT NULL,
    status       VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    remark       VARCHAR(255)  NULL,
    ext_json     TEXT          NULL COMMENT '自定义字段值',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sal_rt_doc_no (doc_no),
    KEY idx_sal_rt_date (return_date),
    KEY idx_sal_rt_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '销售退货单';

CREATE TABLE sal_return_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    return_id   BIGINT        NOT NULL,
    line_no     INT           NOT NULL,
    material_id BIGINT        NOT NULL,
    qty         DECIMAL(18,4) NOT NULL,
    price       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '参考退货单价',
    batch_no    VARCHAR(64)   NULL,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_sal_ri_return (return_id),
    KEY idx_sal_ri_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '销售退货单明细';

CREATE TABLE pur_return (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no       VARCHAR(32)   NOT NULL COMMENT '单号 PR-YYYYMMDD-XXXX',
    supplier_id  BIGINT        NOT NULL,
    warehouse_id BIGINT        NOT NULL COMMENT '退货出库仓',
    return_date  DATE          NOT NULL,
    status       VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    remark       VARCHAR(255)  NULL,
    ext_json     TEXT          NULL COMMENT '自定义字段值',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_pur_rt_doc_no (doc_no),
    KEY idx_pur_rt_date (return_date),
    KEY idx_pur_rt_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购退货单';

CREATE TABLE pur_return_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    return_id   BIGINT        NOT NULL,
    line_no     INT           NOT NULL,
    material_id BIGINT        NOT NULL,
    qty         DECIMAL(18,4) NOT NULL,
    price       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '参考退货单价',
    batch_no    VARCHAR(64)   NULL,
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_pur_ri_return (return_id),
    KEY idx_pur_ri_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '采购退货单明细';

ALTER TABLE inv_movement
    ADD COLUMN batch_no VARCHAR(64) NULL COMMENT '批次号（登记，不拆库存行）' AFTER material_id,
    ADD KEY idx_move_batch (warehouse_id, material_id, batch_no);
