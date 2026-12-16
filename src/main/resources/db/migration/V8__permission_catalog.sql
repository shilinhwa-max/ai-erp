-- V8：C03 统一权限编码回填（R-06 / 流程文件 §5 步骤 2.1）
-- 旧权限点（inventory:query / finance:query / report:query 等）为死配置，
-- 接口入口改用 hasAuthority 风格编码后，为既有角色幂等补齐等价编码，
-- 保证 OPERATOR 既有操作范围不因切换而收窄。
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT p.role_id, p.perm_code
FROM (
    -- 旧「inventory:query」→ 库存读写 + 基础资料读（原角色可访问 base 接口）
    SELECT rp.role_id, 'inventory:read'   AS perm_code FROM sys_role_perm rp WHERE rp.perm_code = 'inventory:query'
    UNION
    SELECT rp.role_id, 'inventory:write'  FROM sys_role_perm rp WHERE rp.perm_code = 'inventory:query'
    -- 旧「finance:query」→ 财务读写批（原角色可开单与过账）
    UNION
    SELECT rp.role_id, 'finance:read'     FROM sys_role_perm rp WHERE rp.perm_code = 'finance:query'
    UNION
    SELECT rp.role_id, 'finance:write'    FROM sys_role_perm rp WHERE rp.perm_code = 'finance:query'
    UNION
    SELECT rp.role_id, 'finance:approve'  FROM sys_role_perm rp WHERE rp.perm_code = 'finance:query'
    -- 旧「report:query」→ 报表读
    UNION
    SELECT rp.role_id, 'report:read'      FROM sys_role_perm rp WHERE rp.perm_code = 'report:query'
    -- 业务操作角色（持 purchase:*/sale:* 通配）→ 补基础资料与事件读写
    UNION
    SELECT rp.role_id, 'base:read'        FROM sys_role_perm rp WHERE rp.perm_code IN ('purchase:*', 'sale:*')
    UNION
    SELECT rp.role_id, 'base:write'       FROM sys_role_perm rp WHERE rp.perm_code IN ('purchase:*', 'sale:*')
    UNION
    SELECT rp.role_id, 'event:read'       FROM sys_role_perm rp WHERE rp.perm_code IN ('purchase:*', 'sale:*')
    UNION
    SELECT rp.role_id, 'inventory:read'   FROM sys_role_perm rp WHERE rp.perm_code IN ('purchase:*', 'sale:*')
    UNION
    SELECT rp.role_id, 'finance:read'     FROM sys_role_perm rp WHERE rp.perm_code IN ('purchase:*', 'sale:*')
) p
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_perm x WHERE x.role_id = p.role_id AND x.perm_code = p.perm_code
);

-- 清理已被规范码取代的死配置（上面的回填已完成等价映射）
DELETE FROM sys_role_perm WHERE perm_code IN ('inventory:query', 'finance:query', 'report:query');
