-- =====================================================
-- V1: 系统管理基础表（RBAC / 组织 / 审计 / 微信绑定 / 字典）
-- =====================================================

CREATE TABLE sys_org (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    parent_id     BIGINT       NULL COMMENT '上级组织',
    org_code      VARCHAR(32)  NOT NULL COMMENT '组织编码',
    org_name      VARCHAR(64)  NOT NULL COMMENT '组织名称',
    org_type      TINYINT      NOT NULL DEFAULT 1 COMMENT '1公司 2部门 3班组',
    path          VARCHAR(255) NULL COMMENT '层级路径',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by     BIGINT       NULL,
    update_by     BIGINT       NULL,
    is_deleted    TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_org_code (org_code),
    KEY idx_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '组织架构';

CREATE TABLE sys_user (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    username       VARCHAR(64)  NOT NULL COMMENT '登录名',
    password_hash  VARCHAR(128) NOT NULL COMMENT 'BCrypt',
    real_name      VARCHAR(64)  NOT NULL COMMENT '姓名',
    org_id         BIGINT       NULL COMMENT '所属组织',
    dept_id        BIGINT       NULL COMMENT '所属部门(数据域)',
    phone          VARCHAR(20)  NULL,
    email          VARCHAR(64)  NULL,
    status         TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
    last_login_time DATETIME    NULL,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by      BIGINT       NULL,
    update_by      BIGINT       NULL,
    is_deleted     TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_org (org_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '系统用户';

CREATE TABLE sys_role (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    role_code    VARCHAR(32) NOT NULL COMMENT '角色编码',
    role_name    VARCHAR(64) NOT NULL COMMENT '角色名称',
    data_scope   TINYINT     NOT NULL DEFAULT 1 COMMENT '数据域:1全部 2本部门 3本人',
    status       TINYINT     NOT NULL DEFAULT 1,
    remark       VARCHAR(255) NULL,
    create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT      NULL,
    update_by    BIGINT      NULL,
    is_deleted   TINYINT     NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '角色';

CREATE TABLE sys_role_perm (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    role_id     BIGINT      NOT NULL,
    perm_code   VARCHAR(64) NOT NULL COMMENT '如 sale:order:approve',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_perm (role_id, perm_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '角色权限';

CREATE TABLE sys_user_role (
    id          BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL,
    role_id     BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_role (user_id, role_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '用户角色';

CREATE TABLE sys_audit_log (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    user_id      BIGINT        NULL,
    username     VARCHAR(64)   NULL,
    module       VARCHAR(32)   NOT NULL COMMENT '业务模块',
    action       VARCHAR(32)   NOT NULL COMMENT '动作: create/update/approve/delete/login/view',
    target_type  VARCHAR(64)   NULL COMMENT '对象类型',
    target_id    VARCHAR(64)   NULL COMMENT '对象ID',
    detail       JSON          NULL COMMENT '变更明细',
    ip           VARCHAR(64)   NULL,
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user_time (user_id, create_time),
    KEY idx_module_time (module, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '审计日志';

CREATE TABLE sys_bind_request (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    openid       VARCHAR(64) NOT NULL COMMENT '微信openid',
    unionid      VARCHAR(64) NULL,
    user_id      BIGINT      NULL COMMENT '绑定的ERP用户',
    status       TINYINT     NOT NULL DEFAULT 0 COMMENT '0待审批 1已通过 2已拒绝',
    bind_mode    TINYINT     NOT NULL DEFAULT 1 COMMENT '1密码绑定 2管理员审批',
    nickname     VARCHAR(64) NULL,
    avatar_url   VARCHAR(255) NULL,
    approve_by   BIGINT      NULL,
    create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_openid (openid),
    KEY idx_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '小程序绑定申请';

CREATE TABLE sys_dict (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    dict_type   VARCHAR(64)  NOT NULL COMMENT '字典类型',
    dict_code   VARCHAR(64)  NOT NULL COMMENT '编码',
    dict_value  VARCHAR(128) NOT NULL COMMENT '值',
    sort        INT          NOT NULL DEFAULT 0,
    status      TINYINT      NOT NULL DEFAULT 1,
    remark      VARCHAR(255) NULL,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by   BIGINT       NULL,
    update_by   BIGINT       NULL,
    is_deleted  TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_type_code (dict_type, dict_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '数据字典';
