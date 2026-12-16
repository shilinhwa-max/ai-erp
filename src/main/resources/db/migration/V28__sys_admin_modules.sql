-- V28 补齐「系统管理」页面所需的 3 个模块注册项。
-- 背景：打印模板（V26）、AI 机器人（V25）、事件中心（V14 biz_event）后端均已实现，
-- 但注册表里没有对应模块，导致左侧导航无入口、页面无处挂载。
-- 仅新增注册行，不改任何业务表；INSERT IGNORE 保证重复执行/已存在时安全。
INSERT IGNORE INTO sys_module
    (module_code, group_code, industry_code, name, kind, is_std, is_custom, template, description, flow_json, sort_no, is_enabled, is_visible)
VALUES
    ('print', 'platform', NULL, '打印模板', 'own', 0, 0, 'bespoke',
     '单据打印模板：FreeMarker HTML 模板维护、HTML 预览与 PDF 导出（销售/采购/生产单据）', NULL, 11, 1, 1),
    ('event', 'platform', NULL, '事件中心', 'own', 0, 0, 'bespoke',
     '业务事件流水：订单、库存、财务等动作统一留痕，支持按类型/时间检索', NULL, 12, 1, 1),
    ('ai-bot', 'intel', NULL, 'AI 机器人', 'own', 0, 0, 'bespoke',
     '可编排的 AI 机器人：指令配置、定时执行与执行记录追踪', NULL, 8, 1, 1);
