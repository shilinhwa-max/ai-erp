-- =====================================================
-- V19: 生产制造最小闭环（P3b）
-- BOM（多层）→ 生产订单（按 BOM 展开用料）→ 领料/退料 → 完工入库 → MRP 净需求
-- 成本口径：领料按领料仓移动平均出库成本登记；完工入库单位材料成本 =
--   (累计领料成本 - 累计退料成本) / 计划数量；最后一批完工吸收尾差。
-- =====================================================

CREATE TABLE mfg_bom (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    bom_no       VARCHAR(32)   NOT NULL COMMENT 'BOM 编号 BM-YYYYMMDD-XXXX',
    material_id  BIGINT        NOT NULL COMMENT '成品物料',
    version      VARCHAR(16)   NOT NULL DEFAULT 'V1.0' COMMENT '版本号',
    base_qty     DECIMAL(18,4) NOT NULL DEFAULT 1 COMMENT '基准产出数量',
    status       VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/enabled/disabled',
    remark       VARCHAR(255)  NULL,
    ext_json     TEXT          NULL COMMENT '自定义字段值',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mfg_bom_no (bom_no),
    KEY idx_mfg_bom_material (material_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '物料清单 BOM';

CREATE TABLE mfg_bom_item (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    bom_id        BIGINT        NOT NULL,
    line_no       INT           NOT NULL,
    component_id  BIGINT        NOT NULL COMMENT '子件物料',
    qty_per       DECIMAL(18,6) NOT NULL COMMENT '单位用量（每 1 基准产出）',
    loss_rate     DECIMAL(9,4)  NOT NULL DEFAULT 0 COMMENT '损耗率 %',
    remark        VARCHAR(255)  NULL,
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT        NULL,
    update_by     BIGINT        NULL,
    is_deleted    TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_mfg_bom_item_bom (bom_id),
    KEY idx_mfg_bom_item_comp (component_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'BOM 明细';

CREATE TABLE mfg_order (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no              VARCHAR(32)   NOT NULL COMMENT '生产订单号 MO-YYYYMMDD-XXXX',
    material_id         BIGINT        NOT NULL COMMENT '产出成品',
    bom_id              BIGINT        NULL COMMENT '所用 BOM',
    plan_qty            DECIMAL(18,4) NOT NULL COMMENT '计划产量',
    completed_qty       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '累计完工入库量',
    warehouse_id        BIGINT        NOT NULL COMMENT '领料仓',
    target_warehouse_id BIGINT        NOT NULL COMMENT '完工入库仓',
    plan_start_date     DATE          NULL,
    plan_end_date       DATE          NULL,
    status              VARCHAR(16)   NOT NULL DEFAULT 'draft'
                        COMMENT 'draft/released/in_progress/completed/closed/cancelled',
    remark              VARCHAR(255)  NULL,
    ext_json            TEXT          NULL COMMENT '自定义字段值',
    create_time         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by           BIGINT        NULL,
    update_by           BIGINT        NULL,
    is_deleted          TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mfg_mo_doc_no (doc_no),
    KEY idx_mfg_mo_material (material_id),
    KEY idx_mfg_mo_status (status),
    KEY idx_mfg_mo_plan_end (plan_end_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '生产订单';

CREATE TABLE mfg_order_material (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    order_id     BIGINT        NOT NULL,
    line_no      INT           NOT NULL,
    material_id  BIGINT        NOT NULL COMMENT '子件物料',
    required_qty DECIMAL(18,4) NOT NULL COMMENT '需求数量（含损耗）',
    issued_qty   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '累计领料',
    returned_qty DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '累计退料',
    unit_cost    DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '最近领料出库成本单价',
    remark       VARCHAR(255)  NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_mfg_om_order (order_id),
    KEY idx_mfg_om_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '生产订单用料';

CREATE TABLE mfg_issue (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no      VARCHAR(32)   NOT NULL COMMENT '领料/退料单号 MI-YYYYMMDD-XXXX',
    order_id    BIGINT        NOT NULL,
    issue_type  VARCHAR(8)    NOT NULL DEFAULT 'issue' COMMENT 'issue 领料 / return 退料',
    warehouse_id BIGINT       NOT NULL,
    issue_date  DATE          NOT NULL,
    status      VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    remark      VARCHAR(255)  NULL,
    ext_json    TEXT          NULL COMMENT '自定义字段值',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mfg_issue_no (doc_no),
    KEY idx_mfg_issue_order (order_id),
    KEY idx_mfg_issue_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '生产领料/退料单';

CREATE TABLE mfg_issue_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    issue_id    BIGINT        NOT NULL,
    line_no     INT           NOT NULL,
    material_id BIGINT        NOT NULL,
    qty         DECIMAL(18,4) NOT NULL,
    batch_no    VARCHAR(64)   NULL,
    unit_cost   DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '过账时写入',
    amount      DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '过账时写入',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_mfg_ii_issue (issue_id),
    KEY idx_mfg_ii_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '领料/退料明细';

CREATE TABLE mfg_completion (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    doc_no          VARCHAR(32)   NOT NULL COMMENT '完工入库单号 MC-YYYYMMDD-XXXX',
    order_id        BIGINT        NOT NULL,
    warehouse_id    BIGINT        NOT NULL COMMENT '入库仓',
    completion_date DATE          NOT NULL,
    qty             DECIMAL(18,4) NOT NULL COMMENT '完工数量',
    unit_cost       DECIMAL(18,4) NOT NULL DEFAULT 0 COMMENT '过账时写入的单位材料成本',
    amount          DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '过账时写入的成本金额',
    status          VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/posted',
    remark          VARCHAR(255)  NULL,
    ext_json        TEXT          NULL COMMENT '自定义字段值',
    create_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by       BIGINT        NULL,
    update_by       BIGINT        NULL,
    is_deleted      TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mfg_mc_no (doc_no),
    KEY idx_mfg_mc_order (order_id),
    KEY idx_mfg_mc_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '生产完工入库单';

-- 生产制造模块权限：ADMIN 已持 *；OPERATOR 补齐读写与审批
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT r.id, p.perm_code
FROM sys_role r
JOIN (SELECT 'mfg:read' AS perm_code UNION ALL SELECT 'mfg:write' UNION ALL SELECT 'mfg:approve') p
WHERE r.role_code = 'OPERATOR'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_perm x WHERE x.role_id = r.id AND x.perm_code = p.perm_code
  );
