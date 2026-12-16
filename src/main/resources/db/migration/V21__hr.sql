-- =====================================================
-- V21: 人力资源（部门 / 员工档案 / 月度工资表）
-- 工资口径：应发 = 基本工资 + 绩效奖金；实发 = 应发 - 扣款 - 社保公积金。
-- 工资表按「期间 + 员工」唯一，生成后为草稿，可修改明细，确认后不可改，发放后归档。
-- =====================================================

CREATE TABLE hr_department (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    dept_code   VARCHAR(32)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    parent_id   BIGINT       NULL,
    manager_id  BIGINT       NULL,
    status      TINYINT      NOT NULL DEFAULT 1,
    remark      VARCHAR(255) NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT       NULL,
    update_by   BIGINT       NULL,
    is_deleted  TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hr_dept_code (dept_code),
    KEY idx_hr_dept_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '部门';

CREATE TABLE hr_employee (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    emp_no       VARCHAR(32)   NOT NULL COMMENT '工号',
    name         VARCHAR(64)   NOT NULL,
    gender       VARCHAR(8)    NULL COMMENT 'M/F',
    dept_id      BIGINT        NULL,
    position     VARCHAR(64)   NULL COMMENT '岗位',
    hire_date    DATE          NULL,
    leave_date   DATE          NULL,
    status       VARCHAR(16)   NOT NULL DEFAULT 'active' COMMENT 'active/left',
    phone        VARCHAR(32)   NULL,
    email        VARCHAR(128)  NULL,
    base_salary  DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '月基本工资',
    remark       VARCHAR(255)  NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hr_emp_no (emp_no),
    KEY idx_hr_emp_dept (dept_id),
    KEY idx_hr_emp_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '员工档案';

CREATE TABLE hr_payroll (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    period           VARCHAR(7)    NOT NULL COMMENT '工资期间 YYYY-MM',
    emp_id           BIGINT        NOT NULL,
    base_salary      DECIMAL(18,2) NOT NULL DEFAULT 0,
    bonus            DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '绩效/奖金',
    deduction        DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '考勤等扣款',
    social_insurance DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '社保公积金个人部分',
    gross_pay        DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '应发',
    net_pay          DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '实发',
    status           VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/confirmed/paid',
    remark           VARCHAR(255)  NULL,
    create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by        BIGINT        NULL,
    update_by        BIGINT        NULL,
    is_deleted       TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hr_payroll_period_emp (period, emp_id),
    KEY idx_hr_payroll_period (period),
    KEY idx_hr_payroll_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '月度工资表';

-- 人力资源权限：OPERATOR 补齐
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT r.id, p.perm_code
FROM sys_role r
JOIN (SELECT 'hr:read' AS perm_code UNION ALL SELECT 'hr:write' UNION ALL SELECT 'hr:approve') p
WHERE r.role_code = 'OPERATOR'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_perm x WHERE x.role_id = r.id AND x.perm_code = p.perm_code
  );
