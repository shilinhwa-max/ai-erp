-- V29 质量管理 / 人事 / 生产 台账（10 张表）
-- 目标：把「质量管理 6 项 + HR 考勤绩效 + 生产设备/工艺路线」从说明页变成可用台账。
-- 全部为独立台账表，不改动既有业务表；审计列与 BaseEntity 对齐（create_time/update_time/create_by/update_by/is_deleted）。

-- ---------- 质量管理 ----------
CREATE TABLE qc_standard (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)   NOT NULL COMMENT '标准编码',
    name         VARCHAR(128)  NOT NULL COMMENT '标准名称',
    material_id  BIGINT        NULL COMMENT '物料ID（空=通用）',
    inspect_type VARCHAR(16)   NOT NULL DEFAULT 'IQC' COMMENT 'IQC/IPQC/OQC',
    sample_plan  VARCHAR(255)  NULL COMMENT '抽样方案，如 n=5 Ac=0 Re=1',
    aql          DECIMAL(6, 2) NULL COMMENT 'AQL 水平',
    status       TINYINT       NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    remark       VARCHAR(255)  NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    KEY idx_qc_std_material (material_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '检验标准与抽样方案';

CREATE TABLE qc_inspection (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)    NOT NULL COMMENT '检验单号',
    inspect_type VARCHAR(16)    NOT NULL DEFAULT 'IQC' COMMENT 'IQC/IPQC/OQC',
    material_id  BIGINT         NULL COMMENT '物料ID',
    batch_no     VARCHAR(64)    NULL COMMENT '批次号',
    qty          DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '送检数量',
    sample_qty   DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '抽样数量',
    defect_qty   DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '不良数量',
    result       VARCHAR(16)    NOT NULL DEFAULT 'pass' COMMENT 'pass/fail',
    inspector    VARCHAR(64)    NULL COMMENT '检验员',
    inspect_date DATE           NULL COMMENT '检验日期',
    remark       VARCHAR(255)   NULL,
    create_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT         NULL,
    update_by    BIGINT         NULL,
    is_deleted   TINYINT        NOT NULL DEFAULT 0,
    KEY idx_qc_ins_material (material_id),
    KEY idx_qc_ins_date (inspect_date)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '检验记录（IQC/IPQC/OQC）';

CREATE TABLE qc_ng (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    code            VARCHAR(64)    NOT NULL COMMENT '处置单号',
    inspection_code VARCHAR(64)    NULL COMMENT '关联检验单号',
    material_id     BIGINT         NULL,
    batch_no        VARCHAR(64)    NULL,
    qty             DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '不良数量',
    defect_type     VARCHAR(64)    NULL COMMENT '不良类型',
    disposition     VARCHAR(16)    NOT NULL DEFAULT 'rework' COMMENT 'rework/scrap/return/concession',
    status          VARCHAR(16)    NOT NULL DEFAULT 'open' COMMENT 'open/closed',
    handler         VARCHAR(64)    NULL COMMENT '处置人',
    remark          VARCHAR(255)   NULL,
    create_time     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by       BIGINT         NULL,
    update_by       BIGINT         NULL,
    is_deleted      TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '不良品处置与放行';

CREATE TABLE qc_8d (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)  NOT NULL COMMENT '8D 编号',
    title       VARCHAR(128) NOT NULL COMMENT '问题标题',
    source      VARCHAR(64)  NULL COMMENT '来源：客诉/来料/制程/售后',
    material_id BIGINT       NULL,
    batch_no    VARCHAR(64)  NULL,
    severity    VARCHAR(16)  NOT NULL DEFAULT 'medium' COMMENT 'low/medium/high',
    status      VARCHAR(16)  NOT NULL DEFAULT 'd1' COMMENT 'd1..d8/closed',
    owner       VARCHAR(64)  NULL COMMENT '负责人',
    due_date    DATE         NULL COMMENT '截止日期',
    content     TEXT         NULL COMMENT '8D 内容（各步骤）',
    remark      VARCHAR(255) NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT       NULL,
    update_by   BIGINT       NULL,
    is_deleted  TINYINT      NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '8D 报告台账';

CREATE TABLE qc_supplier (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    code           VARCHAR(64)   NOT NULL COMMENT '考核编号',
    supplier_id    BIGINT        NULL COMMENT '供应商ID',
    period         VARCHAR(16)   NOT NULL COMMENT '考核期间 YYYY-MM',
    batch_count    INT           NOT NULL DEFAULT 0 COMMENT '来料批次数',
    defect_batches INT           NOT NULL DEFAULT 0 COMMENT '不良批次数',
    score          DECIMAL(5, 2) NULL COMMENT '得分',
    grade          VARCHAR(8)    NULL COMMENT 'A/B/C/D',
    remark         VARCHAR(255)  NULL,
    create_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT        NULL,
    update_by      BIGINT        NULL,
    is_deleted     TINYINT       NOT NULL DEFAULT 0,
    KEY idx_qc_sup_period (period)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '供应商质量考核';

CREATE TABLE qc_trace (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '追溯记录号',
    material_id BIGINT         NULL,
    batch_no    VARCHAR(64)    NULL COMMENT '批次号',
    doc_type    VARCHAR(32)    NULL COMMENT '来源单据类型',
    doc_id      BIGINT         NULL COMMENT '来源单据ID',
    direction   VARCHAR(8)     NOT NULL DEFAULT 'in' COMMENT 'in/out',
    qty         DECIMAL(18, 4) NOT NULL DEFAULT 0,
    happened_at DATETIME       NULL COMMENT '发生时间',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0,
    KEY idx_qc_trace_batch (batch_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '质量追溯（批次/序列号）';

-- ---------- 人事 ----------
CREATE TABLE hr_attendance (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    emp_id         BIGINT         NOT NULL COMMENT '员工ID',
    period         VARCHAR(16)    NOT NULL COMMENT '期间 YYYY-MM',
    work_days      DECIMAL(6, 1)  NOT NULL DEFAULT 0 COMMENT '应出勤天数',
    actual_days    DECIMAL(6, 1)  NOT NULL DEFAULT 0 COMMENT '实出勤天数',
    late_count     INT            NOT NULL DEFAULT 0 COMMENT '迟到次数',
    absent_days    DECIMAL(6, 1)  NOT NULL DEFAULT 0 COMMENT '缺勤天数',
    leave_days     DECIMAL(6, 1)  NOT NULL DEFAULT 0 COMMENT '请假天数',
    overtime_hours DECIMAL(8, 1)  NOT NULL DEFAULT 0 COMMENT '加班小时',
    remark         VARCHAR(255)   NULL,
    create_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT         NULL,
    update_by      BIGINT         NULL,
    is_deleted     TINYINT        NOT NULL DEFAULT 0,
    UNIQUE KEY uk_hr_att (emp_id, period)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '考勤记录';

CREATE TABLE hr_performance (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    emp_id      BIGINT        NOT NULL COMMENT '员工ID',
    period      VARCHAR(16)   NOT NULL COMMENT '期间 YYYY-MM',
    score       DECIMAL(5, 2) NULL COMMENT '绩效得分',
    grade       VARCHAR(8)    NULL COMMENT 'A/B/C/D',
    reviewer    VARCHAR(64)   NULL COMMENT '考核人',
    comment     VARCHAR(500)  NULL COMMENT '评语',
    create_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT        NULL,
    update_by   BIGINT        NULL,
    is_deleted  TINYINT       NOT NULL DEFAULT 0,
    UNIQUE KEY uk_hr_perf (emp_id, period)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '绩效考核';

-- ---------- 生产 ----------
CREATE TABLE mfg_equipment (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    code                VARCHAR(64)  NOT NULL COMMENT '设备编号',
    name                VARCHAR(128) NOT NULL COMMENT '设备名称',
    type                VARCHAR(64)  NULL COMMENT '设备类型',
    location            VARCHAR(128) NULL COMMENT '存放位置',
    status              VARCHAR(16)  NOT NULL DEFAULT 'running' COMMENT 'running/idle/maintenance/scrapped',
    purchase_date       DATE         NULL,
    maintain_cycle_days INT          NULL COMMENT '保养周期（天）',
    last_maintain_date  DATE         NULL COMMENT '上次保养日期',
    remark              VARCHAR(255) NULL,
    create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by           BIGINT       NULL,
    update_by           BIGINT       NULL,
    is_deleted          TINYINT      NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '设备台账';

CREATE TABLE mfg_routing (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)  NOT NULL COMMENT '工艺路线编码',
    name        VARCHAR(128) NOT NULL COMMENT '工艺路线名称',
    material_id BIGINT       NULL COMMENT '适用物料',
    version     VARCHAR(16)  NOT NULL DEFAULT 'V1',
    steps_json  TEXT         NULL COMMENT '工序步骤 JSON：[{no,name,workcenter,hours}]',
    status      TINYINT      NOT NULL DEFAULT 1,
    remark      VARCHAR(255) NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT       NULL,
    update_by   BIGINT       NULL,
    is_deleted  TINYINT      NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '工艺路线';
