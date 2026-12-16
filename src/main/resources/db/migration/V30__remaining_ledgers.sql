-- V30 补齐剩余自研模块的台账表（18 张）+ 模块改名
-- 覆盖：售前/采购询价/委外/工序委外、条码/序列号/借用归还、MPS/产能/ECN/产品配置、
--       项目/成本中心、计件/人事合同/保险/培训、IoT 设备接入。
-- 全部独立台账表，审计列与 BaseEntity 对齐。

CREATE TABLE pre_sales (
    id               BIGINT PRIMARY KEY AUTO_INCREMENT,
    code             VARCHAR(64)    NOT NULL COMMENT '售前编号',
    customer_id      BIGINT         NULL,
    project_name     VARCHAR(128)   NOT NULL COMMENT '项目名称',
    requirement      VARCHAR(500)   NULL COMMENT '需求要点',
    estimated_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '预计金额',
    win_rate         INT            NOT NULL DEFAULT 0 COMMENT '赢率 %',
    stage            VARCHAR(16)    NOT NULL DEFAULT 'lead' COMMENT 'lead/solution/quoted/won/lost',
    owner            VARCHAR(64)    NULL COMMENT '负责人',
    expect_date      DATE           NULL COMMENT '预计签约日',
    remark           VARCHAR(255)   NULL,
    create_time      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by        BIGINT         NULL,
    update_by        BIGINT         NULL,
    is_deleted       TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '售前分析';

CREATE TABLE purchase_inquiry (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '询价单号',
    material_id BIGINT         NULL,
    qty         DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '询价数量',
    supplier_id BIGINT         NULL,
    quote_price DECIMAL(18, 4) NULL COMMENT '报价单价',
    quote_date  DATE           NULL,
    valid_until DATE           NULL COMMENT '报价有效期',
    status      VARCHAR(16)    NOT NULL DEFAULT 'open' COMMENT 'open/quoted/awarded/closed',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '采购询价';

CREATE TABLE outsourcing_order (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '委外单号',
    material_id BIGINT         NULL,
    supplier_id BIGINT         NULL,
    qty         DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '委外数量',
    out_date    DATE           NULL,
    due_date    DATE           NULL COMMENT '要求回厂日',
    in_qty      DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '已回厂数量',
    status      VARCHAR(16)    NOT NULL DEFAULT 'open' COMMENT 'open/processing/received/closed',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '委外管理';

CREATE TABLE op_outsource (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)    NOT NULL COMMENT '工序委外单号',
    process_name VARCHAR(64)    NOT NULL COMMENT '工序名称',
    material_id  BIGINT         NULL,
    supplier_id  BIGINT         NULL,
    qty          DECIMAL(18, 4) NOT NULL DEFAULT 0,
    out_date     DATE           NULL,
    due_date     DATE           NULL,
    status       VARCHAR(16)    NOT NULL DEFAULT 'open' COMMENT 'open/processing/received',
    remark       VARCHAR(255)   NULL,
    create_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT         NULL,
    update_by    BIGINT         NULL,
    is_deleted   TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '工序委外';

CREATE TABLE inv_barcode (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)    NOT NULL COMMENT '条码编号',
    material_id  BIGINT         NULL,
    barcode      VARCHAR(128)   NOT NULL COMMENT '条码内容',
    qty          DECIMAL(18, 4) NOT NULL DEFAULT 0,
    warehouse_id BIGINT         NULL,
    status       VARCHAR(16)    NOT NULL DEFAULT 'active' COMMENT 'active/used/void',
    remark       VARCHAR(255)   NULL,
    create_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT         NULL,
    update_by    BIGINT         NULL,
    is_deleted   TINYINT        NOT NULL DEFAULT 0,
    KEY idx_inv_barcode_code (barcode)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存条码';

CREATE TABLE inv_serial (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)  NOT NULL COMMENT '序列号记录号',
    material_id  BIGINT       NULL,
    serial_no    VARCHAR(128) NOT NULL COMMENT '序列号',
    status       VARCHAR(16)  NOT NULL DEFAULT 'in_stock' COMMENT 'in_stock/issued/returned/scrapped',
    warehouse_id BIGINT       NULL,
    doc_type     VARCHAR(32)  NULL COMMENT '来源单据类型',
    doc_id       BIGINT       NULL,
    in_date      DATE         NULL,
    remark       VARCHAR(255) NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0,
    KEY idx_inv_serial_no (serial_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '序列号管理';

CREATE TABLE loan_return (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '借用单号',
    material_id BIGINT         NULL,
    qty         DECIMAL(18, 4) NOT NULL DEFAULT 0,
    borrower    VARCHAR(64)    NULL COMMENT '借用人',
    borrow_date DATE           NULL,
    due_date    DATE           NULL COMMENT '应归还日',
    return_date DATE           NULL COMMENT '实际归还日',
    status      VARCHAR(16)    NOT NULL DEFAULT 'borrowed' COMMENT 'borrowed/returned/overdue',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '借用归还';

CREATE TABLE mps_plan (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    code          VARCHAR(64)    NOT NULL COMMENT '计划编号',
    material_id   BIGINT         NULL,
    period        VARCHAR(16)    NOT NULL COMMENT '计划期间 YYYY-MM',
    plan_qty      DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '计划产量',
    confirmed_qty DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '已下达量',
    status        VARCHAR(16)    NOT NULL DEFAULT 'draft' COMMENT 'draft/confirmed/released/closed',
    remark        VARCHAR(255)   NULL,
    create_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT         NULL,
    update_by     BIGINT         NULL,
    is_deleted    TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '主生产计划 MPS';

CREATE TABLE mfg_capacity (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    code            VARCHAR(64)    NOT NULL COMMENT '产能记录号',
    workcenter      VARCHAR(64)    NOT NULL COMMENT '工作中心',
    period          VARCHAR(16)    NOT NULL COMMENT '期间 YYYY-MM',
    available_hours DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '可用工时',
    load_hours      DECIMAL(10, 2) NOT NULL DEFAULT 0 COMMENT '负荷工时',
    efficiency      DECIMAL(6, 2)  NULL COMMENT '效率 %',
    remark          VARCHAR(255)   NULL,
    create_time     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by       BIGINT         NULL,
    update_by       BIGINT         NULL,
    is_deleted      TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '产能管理';

CREATE TABLE mfg_ecn (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT,
    code           VARCHAR(64)  NOT NULL COMMENT 'ECN 编号',
    title          VARCHAR(128) NOT NULL COMMENT '变更标题',
    material_id    BIGINT       NULL,
    change_type    VARCHAR(32)  NULL COMMENT '设计/工艺/物料替代',
    reason         VARCHAR(500) NULL,
    status         VARCHAR(16)  NOT NULL DEFAULT 'draft' COMMENT 'draft/reviewing/approved/rejected',
    applicant      VARCHAR(64)  NULL,
    effective_date DATE         NULL,
    remark         VARCHAR(255) NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT       NULL,
    update_by      BIGINT       NULL,
    is_deleted     TINYINT      NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '工程变更 ECN';

CREATE TABLE product_config (
    id                  BIGINT PRIMARY KEY AUTO_INCREMENT,
    code                VARCHAR(64)  NOT NULL COMMENT '配置编号',
    name                VARCHAR(128) NOT NULL COMMENT '配置名称',
    product_material_id BIGINT       NULL COMMENT '产品物料',
    options_json        TEXT         NULL COMMENT '可选配置 JSON',
    status              TINYINT      NOT NULL DEFAULT 1,
    remark              VARCHAR(255) NULL,
    create_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by           BIGINT       NULL,
    update_by           BIGINT       NULL,
    is_deleted          TINYINT      NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '产品配置';

CREATE TABLE project_info (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '项目编号',
    name        VARCHAR(128)   NOT NULL COMMENT '项目名称',
    customer_id BIGINT         NULL,
    manager     VARCHAR(64)    NULL,
    start_date  DATE           NULL,
    end_date    DATE           NULL,
    budget      DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '预算',
    actual_cost DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '实际成本',
    status      VARCHAR(16)    NOT NULL DEFAULT 'planning' COMMENT 'planning/running/done/paused',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '项目管理';

CREATE TABLE cost_center (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '成本中心编码',
    name        VARCHAR(128)   NOT NULL COMMENT '成本中心名称',
    type        VARCHAR(32)    NULL COMMENT '类型：部门/车间/项目',
    owner       VARCHAR(64)    NULL COMMENT '负责人',
    period      VARCHAR(16)    NULL COMMENT '期间 YYYY-MM',
    budget      DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '预算',
    used        DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '已用',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '成本中心';

CREATE TABLE hr_piece_rate (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    emp_id       BIGINT         NOT NULL COMMENT '员工ID',
    period       VARCHAR(16)    NOT NULL COMMENT '期间 YYYY-MM',
    process_name VARCHAR(64)    NULL COMMENT '工序',
    qty          DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '完成数量',
    unit_price   DECIMAL(18, 4) NOT NULL DEFAULT 0 COMMENT '计件单价',
    amount       DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '计件金额',
    status       VARCHAR(16)    NOT NULL DEFAULT 'draft' COMMENT 'draft/confirmed/paid',
    remark       VARCHAR(255)   NULL,
    create_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT         NULL,
    update_by    BIGINT         NULL,
    is_deleted   TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '计件工资';

CREATE TABLE hr_labor_contract (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT,
    emp_id        BIGINT       NOT NULL COMMENT '员工ID',
    contract_no   VARCHAR(64)  NOT NULL COMMENT '合同编号',
    contract_type VARCHAR(32)  NULL COMMENT '固定期限/无固定期限/实习/劳务',
    sign_date     DATE         NULL,
    start_date    DATE         NULL,
    end_date      DATE         NULL,
    status        VARCHAR(16)  NOT NULL DEFAULT 'active' COMMENT 'active/expired/terminated',
    remark        VARCHAR(255) NULL,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT       NULL,
    update_by     BIGINT       NULL,
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    KEY idx_hr_contract_emp (emp_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '人事合同';

CREATE TABLE hr_insurance (
    id              BIGINT PRIMARY KEY AUTO_INCREMENT,
    emp_id          BIGINT         NOT NULL COMMENT '员工ID',
    type            VARCHAR(32)    NOT NULL DEFAULT '社保' COMMENT '社保/公积金/商业险',
    base_amount     DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '缴费基数',
    company_amount  DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '单位缴纳',
    personal_amount DECIMAL(18, 2) NOT NULL DEFAULT 0 COMMENT '个人缴纳',
    start_period    VARCHAR(16)    NULL COMMENT '起始期间',
    end_period      VARCHAR(16)    NULL COMMENT '终止期间',
    remark          VARCHAR(255)   NULL,
    create_time     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by       BIGINT         NULL,
    update_by       BIGINT         NULL,
    is_deleted      TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '保险福利';

CREATE TABLE hr_training (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    code        VARCHAR(64)    NOT NULL COMMENT '培训编号',
    title       VARCHAR(128)   NOT NULL COMMENT '培训主题',
    trainer     VARCHAR(64)    NULL COMMENT '讲师',
    start_date  DATE           NULL,
    end_date    DATE           NULL,
    hours       DECIMAL(8, 1)  NOT NULL DEFAULT 0 COMMENT '学时',
    attendees   INT            NOT NULL DEFAULT 0 COMMENT '参训人数',
    status      VARCHAR(16)    NOT NULL DEFAULT 'planned' COMMENT 'planned/running/done',
    remark      VARCHAR(255)   NULL,
    create_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT         NULL,
    update_by   BIGINT         NULL,
    is_deleted  TINYINT        NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '培训管理';

CREATE TABLE iot_device (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT,
    code         VARCHAR(64)  NOT NULL COMMENT '设备编码',
    name         VARCHAR(128) NOT NULL COMMENT '设备名称',
    type         VARCHAR(32)  NULL COMMENT '扫码枪/RFID/打印机/PLC',
    protocol     VARCHAR(32)  NULL COMMENT 'HTTP/MQTT/TCP',
    endpoint     VARCHAR(255) NULL COMMENT '接入地址',
    status       VARCHAR(16)  NOT NULL DEFAULT 'offline' COMMENT 'online/offline/disabled',
    last_seen_at DATETIME     NULL COMMENT '最后上报时间',
    remark       VARCHAR(255) NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT       NULL,
    update_by    BIGINT       NULL,
    is_deleted   TINYINT      NOT NULL DEFAULT 0
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = 'IoT 设备接入';

-- 模块改名：在线 XT Agent → Agent
UPDATE sys_module
   SET name        = 'Agent',
       custom_name = NULL,
       description = '智能体工作台：工具目录、授权策略与对话入口（原 XT Agent）'
 WHERE module_code = 'xt-agent';
