-- 审批流引擎最小可用（V24）

CREATE TABLE approval_process (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    code        VARCHAR(64)  NOT NULL COMMENT '流程编码',
    name        VARCHAR(120) NOT NULL COMMENT '流程名称',
    module_code VARCHAR(64)           COMMENT '关联业务模块（如 mfg_order/pur_order/sal_order）',
    status      VARCHAR(16)  NOT NULL DEFAULT 'enabled' COMMENT 'enabled/disabled',
    created_at  DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批流程定义';

CREATE TABLE approval_step (
    id            BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    process_id    BIGINT       NOT NULL COMMENT '流程 ID',
    step_no       INT          NOT NULL COMMENT '步骤序号（从 1 开始）',
    name          VARCHAR(120) NOT NULL COMMENT '步骤名称',
    approver_type VARCHAR(16)  NOT NULL DEFAULT 'role' COMMENT '审批人类型：role/operator',
    approver_role VARCHAR(64)           COMMENT '审批角色编码（approver_type=role 时）',
    approver_id   BIGINT              COMMENT '指定审批人 ID（approver_type=operator 时）',
    node_type     VARCHAR(16)  NOT NULL DEFAULT 'serial' COMMENT 'serial（串行）/ counter（会签：全部通过）/ any（或签：任一通过）',
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_process_step (process_id, step_no),
    KEY idx_process (process_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批步骤定义';

CREATE TABLE approval_instance (
    id             BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    process_id     BIGINT       NOT NULL COMMENT '流程定义 ID',
    biz_type       VARCHAR(64)  NOT NULL COMMENT '业务类型',
    biz_id         BIGINT       NOT NULL COMMENT '业务单据 ID',
    status         VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT 'pending/approved/rejected',
    current_step_no INT         NOT NULL DEFAULT 1 COMMENT '当前执行到的步骤序号',
    applicant_id   BIGINT       NOT NULL COMMENT '申请人 ID',
    comment        TEXT                  COMMENT '备注/驳回原因',
    created_at     DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at   DATETIME              COMMENT '完成时间',
    UNIQUE KEY uk_biz (biz_type, biz_id),
    KEY idx_applicant (applicant_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批实例';

CREATE TABLE approval_task (
    id           BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    instance_id  BIGINT       NOT NULL COMMENT '实例 ID',
    step_id      BIGINT       NOT NULL COMMENT '步骤定义 ID',
    assignee_id  BIGINT       NOT NULL COMMENT '被指派人 ID（待办人）',
    status       VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT 'pending/approved/rejected/transferred',
    comment      TEXT                  COMMENT '审批意见',
    created_at   DATETIME DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME              COMMENT '完成时间',
    KEY idx_instance (instance_id),
    KEY idx_assignee_status (assignee_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批任务（待办/已办）';

-- 补权限：审批流相关操作归到 system 域
-- 现有 ADMIN * 已覆盖，OPERATOR 如需审批权限需补充；此处暂由业务分配
