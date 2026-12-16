-- =====================================================
-- V20: 客户协同 CRM（商机 / 跟进 / 合同）
-- 商机阶段：new → qualify → proposal → negotiation → won / lost（赢单/输单为终态）
-- 合同：draft → active（生效）→ completed / terminated
-- =====================================================

CREATE TABLE crm_opportunity (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    opp_no              VARCHAR(32)   NOT NULL COMMENT '商机编号 OPP-YYYYMMDD-XXXX',
    customer_id         BIGINT        NOT NULL,
    name                VARCHAR(128)  NOT NULL COMMENT '商机名称',
    stage               VARCHAR(16)   NOT NULL DEFAULT 'new'
                        COMMENT 'new/qualify/proposal/negotiation/won/lost',
    est_amount          DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '预计金额',
    win_rate            INT           NOT NULL DEFAULT 10 COMMENT '赢单概率 %',
    owner_id            BIGINT        NULL COMMENT '负责人',
    expected_close_date DATE          NULL,
    source              VARCHAR(32)   NULL COMMENT '来源：电话/拜访/展会/转介绍/线上',
    remark              VARCHAR(255)  NULL,
    ext_json            TEXT          NULL COMMENT '自定义字段值',
    create_time         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time         DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by           BIGINT        NULL,
    update_by           BIGINT        NULL,
    is_deleted          TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_crm_opp_no (opp_no),
    KEY idx_crm_opp_customer (customer_id),
    KEY idx_crm_opp_stage (stage)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'CRM 商机';

CREATE TABLE crm_follow (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    customer_id  BIGINT        NOT NULL,
    opp_id       BIGINT        NULL COMMENT '关联商机（可空）',
    follow_time  DATETIME      NOT NULL,
    follow_type  VARCHAR(16)   NOT NULL DEFAULT 'call' COMMENT 'call/visit/email/wechat/other',
    content      VARCHAR(1000) NOT NULL COMMENT '跟进内容',
    next_action  VARCHAR(255)  NULL COMMENT '下一步动作',
    next_date    DATE          NULL COMMENT '下次跟进日期',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_crm_follow_customer (customer_id, follow_time),
    KEY idx_crm_follow_opp (opp_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'CRM 跟进记录';

CREATE TABLE crm_contract (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    contract_no  VARCHAR(32)   NOT NULL COMMENT '合同编号 CT-YYYYMMDD-XXXX',
    customer_id  BIGINT        NOT NULL,
    opp_id       BIGINT        NULL,
    name         VARCHAR(128)  NOT NULL COMMENT '合同名称',
    sign_date    DATE          NOT NULL,
    start_date   DATE          NULL,
    end_date     DATE          NULL,
    amount       DECIMAL(18,2) NOT NULL DEFAULT 0,
    tax_rate     DECIMAL(9,4)  NOT NULL DEFAULT 0 COMMENT '税率 %',
    status       VARCHAR(16)   NOT NULL DEFAULT 'draft' COMMENT 'draft/active/completed/terminated',
    remark       VARCHAR(255)  NULL,
    ext_json     TEXT          NULL COMMENT '自定义字段值',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    create_by    BIGINT        NULL,
    update_by    BIGINT        NULL,
    is_deleted   TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_crm_ct_no (contract_no),
    KEY idx_crm_ct_customer (customer_id),
    KEY idx_crm_ct_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = 'CRM 合同';

-- 菜单：商机 / 合同（归入客户协同分组）
INSERT INTO sys_module (module_code, group_code, name, kind, is_std, template, description, flow_json, sort_no)
SELECT 'crm-opportunity', 'crm', '商机管理', 'own', 0, 'doc',
       '商机登记、阶段推进、赢单/输单、销售漏斗',
       '["商机登记","资格确认","方案/报价","商务谈判","赢单转合同 / 输单归档"]', 1
WHERE NOT EXISTS (SELECT 1 FROM sys_module WHERE module_code = 'crm-opportunity');

INSERT INTO sys_module (module_code, group_code, name, kind, is_std, template, description, flow_json, sort_no)
SELECT 'crm-contract', 'crm', '合同管理', 'own', 0, 'doc',
       '合同台账、生效/完成/终止、金额与税率',
       '["合同起草","生效","履约跟踪","完成 / 终止"]', 2
WHERE NOT EXISTS (SELECT 1 FROM sys_module WHERE module_code = 'crm-contract');

-- CRM 权限：OPERATOR 补齐读写与审批
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT r.id, p.perm_code
FROM sys_role r
JOIN (SELECT 'crm:read' AS perm_code UNION ALL SELECT 'crm:write' UNION ALL SELECT 'crm:approve') p
WHERE r.role_code = 'OPERATOR'
  AND NOT EXISTS (
      SELECT 1 FROM sys_role_perm x WHERE x.role_id = r.id AND x.perm_code = p.perm_code
  );
