-- V15：菜单全量重组（自有分组分类）+ 品牌清洗（去除 U8 遗留命名）+ is_u8 → is_std
-- 说明：V12 的 15 个分组重排为 15 个自有分组（新增 sales/purchase/inventory/funds/intel，
--       删除 supply/finservice/bi/ai-native/product），113 个模块重新归组排序，UFO/UAP/WEB/对标 U8 等遗留名清理。
-- 注意：本迁移不改 V12（Flyway checksum 保护），只做增量调整；custom_name（用户自定义名）保留不动。

ALTER TABLE sys_module CHANGE COLUMN is_u8 is_std TINYINT NOT NULL DEFAULT 0 COMMENT '1=标准模块（框架基线）';

-- 1. 分组重排：复用组改序改名，新组插入，旧组删除（其模块已迁移）
UPDATE sys_module_group SET name = '工作台', icon = 'dash', sort_no = 1 WHERE group_code = 'home';
UPDATE sys_module_group SET icon = 'factory', sort_no = 5 WHERE group_code = 'production';
UPDATE sys_module_group SET name = '质量管理', icon = 'shield', sort_no = 6 WHERE group_code = 'quality';
UPDATE sys_module_group SET name = '财务会计', icon = 'calc', sort_no = 7 WHERE group_code = 'finance';
UPDATE sys_module_group SET name = '管理会计', icon = 'chart', sort_no = 9 WHERE group_code = 'accounting';
UPDATE sys_module_group SET name = '税务管理', icon = 'file', sort_no = 10 WHERE group_code = 'tax';
UPDATE sys_module_group SET name = '集团应用', icon = 'layers', sort_no = 11 WHERE group_code = 'group';
UPDATE sys_module_group SET name = '人力资源', icon = 'users', sort_no = 12 WHERE group_code = 'hr';
UPDATE sys_module_group SET name = '客户协同', icon = 'bulb', sort_no = 13 WHERE group_code = 'crm';
UPDATE sys_module_group SET name = '平台管理', icon = 'cog', sort_no = 15 WHERE group_code = 'platform';

INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES
('sales', '销售管理', 'tag', 2, 0),
('purchase', '采购供应', 'cart', 3, 0),
('inventory', '库存管理', 'box', 4, 0),
('funds', '资金费用', 'wallet', 8, 0),
('intel', '数据智能', 'spark', 14, 0);

DELETE FROM sys_module_group WHERE group_code IN ('supply', 'finservice', 'bi', 'ai-native', 'product');

-- 2. 模块重新归组与排序（按新分组视图排定 sort_no）
UPDATE sys_module SET group_code = 'sales', sort_no = CASE module_code
  WHEN 'sales' THEN 1 WHEN 'pre-sales' THEN 2 WHEN 'contract' THEN 3 WHEN 'retail' THEN 4
  WHEN 'distribution' THEN 5 WHEN 'ecom' THEN 6 WHEN 'web-sc' THEN 7 END
WHERE module_code IN ('sales', 'pre-sales', 'contract', 'retail', 'distribution', 'ecom', 'web-sc');

UPDATE sys_module SET group_code = 'purchase', sort_no = CASE module_code
  WHEN 'purchase' THEN 1 WHEN 'purchase-inquiry' THEN 2 WHEN 'outsourcing' THEN 3
  WHEN 'vmi' THEN 4 WHEN 'import' THEN 5 WHEN 'export' THEN 6 END
WHERE module_code IN ('purchase', 'purchase-inquiry', 'outsourcing', 'vmi', 'import', 'export');

UPDATE sys_module SET group_code = 'inventory', sort_no = CASE module_code
  WHEN 'inventory' THEN 1 WHEN 'inv-barcode' THEN 2 WHEN 'inv-accounting' THEN 3
  WHEN 'serial' THEN 4 WHEN 'loan-return' THEN 5 END
WHERE module_code IN ('inventory', 'inv-barcode', 'inv-accounting', 'serial', 'loan-return');

UPDATE sys_module SET group_code = 'production', sort_no = CASE module_code
  WHEN 'production' THEN 1 WHEN 'bom' THEN 2 WHEN 'mps' THEN 3 WHEN 'mrp' THEN 4
  WHEN 'capacity' THEN 5 WHEN 'mo' THEN 6 WHEN 'shop' THEN 7 WHEN 'op-outsource' THEN 8
  WHEN 'ecn' THEN 9 WHEN 'equipment' THEN 10 WHEN 'product-config' THEN 11
  WHEN 'multi-plant' THEN 12 WHEN 'routing' THEN 13 WHEN 'plm' THEN 14 WHEN 'pdm-doc' THEN 15 END
WHERE module_code IN ('production', 'bom', 'mps', 'mrp', 'capacity', 'mo', 'shop', 'op-outsource',
                      'ecn', 'equipment', 'product-config', 'multi-plant', 'routing', 'plm', 'pdm-doc');

UPDATE sys_module SET group_code = 'quality', sort_no = CASE module_code
  WHEN 'quality-mgmt' THEN 1 WHEN 'quality' THEN 2 WHEN 'quality-new' THEN 3 WHEN 'quality-report' THEN 4
  WHEN 'quality-inspect' THEN 5 WHEN 'qc-standard' THEN 6 WHEN 'qc-ng' THEN 7 WHEN 'qc-supplier' THEN 8
  WHEN 'qc-trace' THEN 9 WHEN 'qc-spc' THEN 10 WHEN 'gsp' THEN 11 END
WHERE module_code IN ('quality-mgmt', 'quality', 'quality-new', 'quality-report', 'quality-inspect',
                      'qc-standard', 'qc-ng', 'qc-supplier', 'qc-trace', 'qc-spc', 'gsp');

UPDATE sys_module SET group_code = 'finance', sort_no = CASE module_code
  WHEN 'gl' THEN 1 WHEN 'cashier' THEN 2 WHEN 'ar' THEN 3 WHEN 'ap' THEN 4 WHEN 'invoice' THEN 5
  WHEN 'fa' THEN 6 WHEN 'fa-barcode' THEN 7 WHEN 'fa-assess' THEN 8 WHEN 'ufo' THEN 9 WHEN 'web-fin' THEN 10 END
WHERE module_code IN ('gl', 'cashier', 'ar', 'ap', 'invoice', 'fa', 'fa-barcode', 'fa-assess', 'ufo', 'web-fin');

UPDATE sys_module SET group_code = 'funds', sort_no = CASE module_code
  WHEN 'fund' THEN 1 WHEN 'ebank' THEN 2 WHEN 'expense' THEN 3 WHEN 'reimbursement' THEN 4 WHEN 'note' THEN 5
  WHEN 'settlement' THEN 6 WHEN 'cashflow' THEN 7 WHEN 'company-recon' THEN 8 WHEN 'wealth' THEN 9
  WHEN 'factoring' THEN 10 END
WHERE module_code IN ('fund', 'ebank', 'expense', 'reimbursement', 'note', 'settlement',
                      'cashflow', 'company-recon', 'wealth', 'factoring');

UPDATE sys_module SET group_code = 'accounting', sort_no = CASE module_code
  WHEN 'cost-mgmt' THEN 1 WHEN 'std-cost' THEN 2 WHEN 'item-cost' THEN 3 WHEN 'profit-assess' THEN 4
  WHEN 'budget' THEN 5 WHEN 'expense-budget' THEN 6 WHEN 'project' THEN 7 WHEN 'cost' THEN 8 END
WHERE module_code IN ('cost-mgmt', 'std-cost', 'item-cost', 'profit-assess', 'budget', 'expense-budget', 'project', 'cost');

UPDATE sys_module SET group_code = 'tax', sort_no = CASE module_code
  WHEN 'vat-input' THEN 1 WHEN 'vat-output' THEN 2 WHEN 'tax-declare' THEN 3 WHEN 'tax-risk' THEN 4 WHEN 'iit' THEN 5 END
WHERE module_code IN ('vat-input', 'vat-output', 'tax-declare', 'tax-risk', 'iit');

UPDATE sys_module SET group_code = 'group', sort_no = CASE module_code
  WHEN 'group-fin' THEN 1 WHEN 'consolidation' THEN 2 WHEN 'group-budget' THEN 3 END
WHERE module_code IN ('group-fin', 'consolidation', 'group-budget');

UPDATE sys_module SET group_code = 'hr', sort_no = CASE module_code
  WHEN 'hr-base' THEN 1 WHEN 'hr' THEN 2 WHEN 'payroll' THEN 3 WHEN 'piece-rate' THEN 4 WHEN 'labor-contract' THEN 5
  WHEN 'attendance' THEN 6 WHEN 'insurance' THEN 7 WHEN 'training' THEN 8 WHEN 'performance' THEN 9
  WHEN 'ess' THEN 10 WHEN 'mss' THEN 11 END
WHERE module_code IN ('hr-base', 'hr', 'payroll', 'piece-rate', 'labor-contract', 'attendance',
                      'insurance', 'training', 'performance', 'ess', 'mss');

UPDATE sys_module SET group_code = 'crm', sort_no = CASE module_code
  WHEN 'crm-marketing' THEN 1 WHEN 'service' THEN 2 WHEN 'oa' THEN 3 WHEN 'workflow' THEN 4 WHEN 'message' THEN 5 END
WHERE module_code IN ('crm-marketing', 'service', 'oa', 'workflow', 'message');

UPDATE sys_module SET group_code = 'intel', sort_no = CASE module_code
  WHEN 'bi' THEN 1 WHEN 'bi-pro' THEN 2 WHEN 'mobile' THEN 3 WHEN 'ai' THEN 4 WHEN 'ai-tasks' THEN 5
  WHEN 'coverage' THEN 6 WHEN 'xt-agent' THEN 7 END
WHERE module_code IN ('bi', 'bi-pro', 'mobile', 'ai', 'ai-tasks', 'coverage', 'xt-agent');

UPDATE sys_module SET group_code = 'platform', sort_no = CASE module_code
  WHEN 'org' THEN 1 WHEN 'perm-data' THEN 2 WHEN 'report-center' THEN 3 WHEN 'uap' THEN 4 WHEN 'iot' THEN 5
  WHEN 'ops' THEN 6 WHEN 'master' THEN 7 WHEN 'arch' THEN 8 WHEN 'custom-field' THEN 9 END
WHERE module_code IN ('org', 'perm-data', 'report-center', 'uap', 'iot', 'ops', 'master', 'arch', 'custom-field');

-- 3. 品牌清洗：U8/用友 遗留命名与描述清理
UPDATE sys_module SET name = '经营看板' WHERE module_code = 'dash';
UPDATE sys_module SET name = '财务报表工具' WHERE module_code = 'ufo';
UPDATE sys_module SET name = '二次开发平台' WHERE module_code = 'uap';
UPDATE sys_module SET name = '在线财务' WHERE module_code = 'web-fin';
UPDATE sys_module SET name = '在线购销' WHERE module_code = 'web-sc';
UPDATE sys_module SET name = '模块覆盖对照', description = '全模块覆盖清单与本平台逐项对照' WHERE module_code = 'coverage';
UPDATE sys_module SET name = '自定义字段', description = '自定义字段与单据自定义项' WHERE module_code = 'custom-field';
UPDATE sys_module SET description = '质量计划 / 检验 / 控制 / 分析 / 评估 一体视图' WHERE module_code = 'quality-mgmt';
UPDATE sys_module SET description = '报表设计与取数公式' WHERE module_code = 'report-center';
