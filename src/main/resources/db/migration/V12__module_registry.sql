-- V12：模块注册表（对标框架全量菜单树）+ 模块名称用户自定义
-- 15 个分组 / 113 个模块（112 个来自翔泰框架 + 本平台 AI 任务模块）。
-- custom_name 非空时优先展示（用户可自定义任意模块/分组名称）；is_visible 控制导航显隐；is_enabled 供按需启用。
CREATE TABLE sys_module_group (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    group_code  VARCHAR(32)  NOT NULL COMMENT '分组编码',
    name        VARCHAR(64)  NOT NULL COMMENT '默认名称',
    custom_name VARCHAR(64)  NULL COMMENT '用户自定义名称（优先展示）',
    icon        VARCHAR(32)  NULL COMMENT '图标标识',
    sort_no     INT          NOT NULL DEFAULT 0 COMMENT '排序',
    is_solo     TINYINT      NOT NULL DEFAULT 0 COMMENT '1=单项分组（首页）',
    is_enabled  TINYINT      NOT NULL DEFAULT 1 COMMENT '1=启用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_module_group_code (group_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '模块分组（名称可自定义）';

CREATE TABLE sys_module (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    module_code VARCHAR(64)  NOT NULL COMMENT '模块编码（框架路由）',
    group_code  VARCHAR(32)  NOT NULL COMMENT '所属分组',
    name        VARCHAR(64)  NOT NULL COMMENT '默认名称',
    custom_name VARCHAR(64)  NULL COMMENT '用户自定义名称（优先展示）',
    kind        VARCHAR(8)   NOT NULL DEFAULT 'own' COMMENT 'own 自研 / int 集成对接 / opt 按需启用',
    is_u8       TINYINT      NOT NULL DEFAULT 0 COMMENT '1=对标用友 U8',
    template    VARCHAR(16)  NOT NULL DEFAULT 'doc' COMMENT '原型模板：bespoke/doc/mst/cfg/ana/rpt/led/flow/gw',
    description VARCHAR(255) NULL COMMENT '描述',
    flow_json   VARCHAR(1000) NULL COMMENT '关键流程 JSON 数组',
    sort_no     INT          NOT NULL DEFAULT 0 COMMENT '排序',
    is_enabled  TINYINT      NOT NULL DEFAULT 1 COMMENT '1=启用（按需启用开关）',
    is_visible  TINYINT      NOT NULL DEFAULT 1 COMMENT '1=导航可见',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_module_code (module_code),
    KEY idx_module_group (group_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '模块注册表（名称可自定义）';

INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('home', '首页', 'dash', 1, 1);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('quality', '品质管理', 'shield', 2, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('production', '生产制造', 'factory', 3, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('supply', '供应链管理', 'box', 4, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('finance', '财务管理', 'calc', 5, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('accounting', '管理会计', 'chart', 6, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('tax', '税务服务', 'file', 7, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('finservice', '金融服务', 'calc', 8, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('group', '集团应用', 'layers', 9, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('hr', '人力资源', 'users', 10, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('crm', '客户关系与协同', 'bulb', 11, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('bi', '商业智能与决策', 'chart', 12, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('platform', '平台与系统管理', 'cog', 13, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('ai-native', '本期原生 AI 能力', 'spark', 14, 0);
INSERT INTO sys_module_group (group_code, name, icon, sort_no, is_solo) VALUES ('product', '产品与研发', 'file', 15, 0);

INSERT INTO sys_module (module_code, group_code, name, kind, is_u8, template, description, flow_json, sort_no) VALUES
('dash', 'home', '工作台', 'own', 0, 'bespoke', '综合看板：指标卡、待办、趋势、快捷入口', NULL, 1),
('quality-mgmt', 'quality', '质量管理总览', 'own', 1, 'ana', '质量计划 / 检验 / 控制 / 分析 / 评估 一体视图（对标 U8 质量管理）', '["质量计划（标准与抽样）","检验执行（IQC / IPQC / OQC）","判定与放行","不良品处置","质量分析与评估"]', 1),
('quality', 'quality', '8D 报告台账', 'own', 0, 'bespoke', '全部 8D 台账：在办、超期、关闭周期、复发率', NULL, 2),
('quality-new', 'quality', 'AI 生成 8D 报告', 'own', 0, 'bespoke', 'AI 出 D1–D8 草稿，人工确认后签发', NULL, 3),
('quality-report', 'quality', '品质月报', 'own', 0, 'bespoke', '每月 1 日自动生成 + AI 摘要与改进建议', NULL, 4),
('quality-inspect', 'quality', '检验记录（IQC/IPQC/OQC）', 'own', 0, 'bespoke', '来料 / 过程 / 出货检验记录与判定', NULL, 5),
('qc-standard', 'quality', '检验标准与抽样方案', 'own', 0, 'cfg', '检验项、判定标准、AQL 抽样方案（GB/T 2828.1）', '["物料 / 工序分类","检验项与判定标准","抽样方案（AQL）","版本与生效","引用与归档"]', 6),
('qc-ng', 'quality', '不良品处置与放行', 'own', 0, 'flow', '隔离 → 评审 → 返工 / 让步 / 报废 / 退供 → 放行', '["发现与标识（红标）","隔离到不良品区","评审（品质 + 责任部门）","处置：返工 / 让步 / 报废 / 退供","重新检验与放行"]', 7),
('qc-supplier', 'quality', '供应商质量考核', 'own', 0, 'ana', '供货质量评分、排名、考核与准入', '["来料检验数据归集","质量评分计算","排名与公示","考核 / 约谈","准入与年度复审"]', 8),
('qc-trace', 'quality', '质量追溯（批次 / 序列号）', 'own', 0, 'doc', '成品 → 原料批次 → 供应商 → 工位 正反向追溯', '["成品 / 出货批次","成品检验记录","生产工单与工序","原料批次与入库单","供应商与来料检验"]', 9),
('qc-spc', 'quality', '质量成本与 SPC', 'opt', 0, 'ana', 'COPQ 质量成本、CPK 与控制图（按需启用）', NULL, 10),
('production', 'production', '生产管理', 'own', 0, 'bespoke', '在制工单、完工率、产能负荷', '["生产订单下达","领料","工序报工","完工汇报","成品入库与成本归集"]', 1),
('bom', 'production', '物料清单 BOM', 'own', 1, 'mst', '多级 BOM、版本与生效期、替代料、损耗率、反查', '["物料与结构维护","多级 BOM 展开","替代料与损耗","版本与生效期","BOM 反查与校核"]', 2),
('mps', 'production', '主生产计划 MPS', 'own', 1, 'doc', '主计划编制、锁定与下达', NULL, 3),
('mrp', 'production', '需求规划 MRP', 'own', 1, 'flow', '净需求运算、计划订单、例外信息', '["销售订单 / 预测","MPS 主生产计划","BOM 展开与净需求运算","计划订单 → 采购 / 生产","例外信息处理"]', 4),
('capacity', 'production', '产能管理', 'own', 1, 'ana', '工作中心负荷、工序产能、排产', '["工作中心与工序定义","产能与工时维护","负荷计算","排产与调整","偏差分析"]', 5),
('mo', 'production', '生产订单', 'own', 1, 'doc', '下达、领料 / 补料、报废、完工入库', '["生产订单下达","领料 / 补料 / 表外领料","工序报工","完工汇报","成品入库与成本归集"]', 6),
('shop', 'production', '车间管理', 'own', 1, 'flow', '派工、工序报工、在制品盘点', '["工单下达","派工到工序 / 工位","报工与领料","在制品盘点","完工入库与工时归集"]', 7),
('op-outsource', 'production', '工序委外', 'own', 1, 'doc', '委外工序、发料、到货检验、核销', '["委外工序下达","发料出库","委外商加工","到货检验","委外核销与入库"]', 8),
('ecn', 'production', '工程变更 ECN', 'own', 1, 'flow', '变更申请、影响分析、生效与切换', '["变更申请","影响分析（BOM / 库存 / 在制）","评审与批准","生效日期与切换","首件确认与关闭"]', 9),
('equipment', 'production', '设备管理', 'own', 1, 'mst', '设备台账、点检、维修、备件', NULL, 10),
('product-config', 'production', '产品配置', 'own', 1, 'cfg', 'ATO / PTO 选配与特征件定义', NULL, 11),
('multi-plant', 'production', '多工厂', 'opt', 1, 'ana', '多工厂计划与协同（按需启用）', NULL, 12),
('routing', 'production', '工艺路线', 'own', 1, 'mst', '工序、工步、工时与替代工序定义', '["工序与工步定义","工时与设备资源","替代工序","版本与生效","引用到生产订单"]', 13),
('purchase', 'supply', '采购管理', 'own', 1, 'bespoke', '请购 → 询价 → 订单 → 到货 → 入库 → 发票 → 结算', '["请购单","询价 / 比价","采购订单","到货与报检","入库","发票与采购结算"]', 1),
('purchase-inquiry', 'supply', '采购询价', 'own', 1, 'doc', '询价单、比价、定价审批', NULL, 2),
('outsourcing', 'supply', '委外管理', 'own', 1, 'doc', '委外订单、发料、到货、核销、分段计价', '["委外订单","发料","到货与检验","入库","核销与分段计价"]', 3),
('sales', 'supply', '销售管理', 'own', 1, 'bespoke', '报价 → 订单 → 发货 → 出库 → 开票 → 收款', '["报价","销售订单","发货与出库","开票","收款与核销"]', 4),
('pre-sales', 'supply', '售前分析', 'own', 1, 'ana', '可用量分析、模拟报价、毛利预估', NULL, 5),
('contract', 'supply', '合同管理', 'own', 1, 'doc', '合同全生命周期、收付款计划、变更、结案', '["合同签订","收付款计划","执行与变更","结算单","结案与归档"]', 6),
('inventory', 'supply', '库存管理', 'own', 1, 'bespoke', '多仓货位、批次、调拨、盘点、库存预警', '["采购到货 / 生产完工","报检与检验","上架入库（批次 / 货位）","库存预警与调拨","出库与盘点"]', 7),
('inv-barcode', 'supply', '库存条码（PC / PDA）', 'own', 1, 'doc', '扫码收发货、上架、盘点', '["条码规则与标签打印","扫码收货","扫码上架 / 移库","扫码拣货出库","扫码盘点"]', 8),
('inv-accounting', 'supply', '存货核算', 'int', 1, 'led', '计价方式、暂估、成本调整（与财务对接）', '["出入库单据归集","计价方式（先进先出 / 移动平均）","暂估与成本调整","月末结账","差异分析与对账"]', 9),
('serial', 'supply', '序列号管理', 'own', 1, 'doc', '序列号台账、正反向追溯', '["序列号生成规则","入库绑定","生产 / 工序过站记录","出货绑定客户","正反向追溯查询"]', 10),
('vmi', 'supply', 'VMI 代管采购', 'opt', 1, 'doc', '供应商管理库存、消耗后结算（按需启用）', NULL, 11),
('loan-return', 'supply', '借用归还', 'own', 1, 'doc', '借出 / 归还登记与在借台账', NULL, 12),
('import', 'supply', '进口管理', 'opt', 1, 'doc', '进口订单、报关、费用（按需启用）', NULL, 13),
('export', 'supply', '出口管理', 'opt', 1, 'doc', '出口订单、结汇、单证（按需启用）', NULL, 14),
('web-sc', 'supply', 'WEB 购销存', 'opt', 1, 'cfg', '异地办事处远程录单（按需启用）', NULL, 15),
('retail', 'supply', '零售管理', 'opt', 1, 'doc', '门店零售与店存（按需启用）', NULL, 16),
('distribution', 'supply', '分销管理', 'opt', 1, 'doc', '分销渠道与库存（按需启用）', NULL, 17),
('gsp', 'supply', 'GSP 质量管理', 'opt', 1, 'doc', '医药 GSP 专项（本企业不适用，按需）', NULL, 18),
('ecom', 'supply', '电商订单中心', 'opt', 1, 'doc', '电商平台订单接入（按需启用）', NULL, 19),
('gl', 'finance', '总账', 'int', 1, 'led', '凭证、账簿、辅助核算、期末结转', NULL, 1),
('cashier', 'finance', '出纳管理', 'int', 1, 'led', '日记账、银行对账、余额调节表', NULL, 2),
('ar', 'finance', '应收管理', 'int', 1, 'led', '发票、收款、核销、账龄分析', NULL, 3),
('ap', 'finance', '应付管理', 'int', 1, 'led', '发票、付款、核销、账龄分析', NULL, 4),
('invoice', 'finance', '发票管理', 'int', 1, 'doc', '销项 / 进项发票、开票与勾稽', NULL, 5),
('fa', 'finance', '固定资产', 'int', 1, 'mst', '资产卡片、折旧、变动、盘点', NULL, 6),
('fa-barcode', 'finance', '固定资产条码', 'int', 1, 'doc', '资产条码与扫码盘点', NULL, 7),
('ufo', 'finance', 'UFO 报表', 'int', 1, 'rpt', '自定义取数报表与财务报表模板', NULL, 8),
('ebank', 'finance', '网上银行', 'int', 1, 'gw', '银企直连、付款、对账接口', NULL, 9),
('expense', 'finance', '网上报销', 'int', 1, 'doc', '借款、报销、费用标准与预算控制', '["借款 / 报销申请","费用标准与预算校验","上级审批","财务复核","付款与凭证回写"]', 10),
('cashflow', 'finance', '现金流量表', 'int', 1, 'rpt', '现金流量表编制与分析', NULL, 11),
('company-recon', 'finance', '公司对账', 'int', 1, 'led', '内外部往来余额调节表', NULL, 12),
('note', 'finance', '票据通', 'int', 1, 'doc', '票据开立、结算、贴现与跟踪', NULL, 13),
('reimbursement', 'finance', '报账中心', 'int', 1, 'doc', '内部往来与非购销结算', NULL, 14),
('fa-assess', 'finance', '专家财务评估', 'int', 1, 'ana', '财务指标分析与风险预警', NULL, 15),
('web-fin', 'finance', 'WEB 财务', 'int', 1, 'cfg', '远程凭证与查询（按需）', NULL, 16),
('settlement', 'finance', '结算中心', 'opt', 1, 'led', '集团内部结算（按需启用）', NULL, 17),
('cost-mgmt', 'accounting', '成本管理', 'int', 1, 'ana', '订单法 / 分步法 / 品种法、费用分配、成本分析', NULL, 1),
('std-cost', 'accounting', '标准成本', 'int', 1, 'rpt', '标准成本制定与差异分析', NULL, 2),
('item-cost', 'accounting', '分项成本', 'int', 1, 'rpt', '按成本项目归集与还原', NULL, 3),
('profit-assess', 'accounting', '利润考核', 'int', 1, 'ana', '内部利润与责任中心考核', NULL, 4),
('budget', 'accounting', '预算管理', 'int', 1, 'ana', '预算编制、控制与执行分析', NULL, 5),
('expense-budget', 'accounting', '费用预算', 'int', 1, 'doc', '部门费用预算与报销控制', NULL, 6),
('fund', 'accounting', '资金管理', 'int', 1, 'led', '资金计划、收支预测、账户管理', NULL, 7),
('project', 'accounting', '项目管理', 'own', 0, 'doc', '项目成本归集与考核（本方案自研）', NULL, 8),
('cost', 'accounting', '成本中心', 'own', 0, 'bespoke', '存量 cl_system 能力迁移 + AI 报价单识别', '["材料库维护","BOM 成本核算","报价单 AI 识别","毛利与报价分析"]', 9),
('vat-input', 'tax', '增值税进项管理', 'int', 1, 'doc', '进项发票采集与认证', NULL, 1),
('vat-output', 'tax', '增值税销项管理', 'int', 1, 'doc', '销项开票与申报数据', NULL, 2),
('tax-declare', 'tax', '纳税申报', 'int', 1, 'rpt', '申报表生成与申报状态跟踪', NULL, 3),
('tax-risk', 'tax', '风控预警', 'int', 1, 'ana', '税负率与涉税风险预警', NULL, 4),
('iit', 'tax', '个税管理', 'int', 1, 'doc', '个税计算与申报', NULL, 5),
('wealth', 'finservice', '企业理财', 'opt', 1, 'ana', '理财产品与收益（按需启用）', NULL, 1),
('factoring', 'finservice', '票据保理', 'opt', 1, 'doc', '票据保理业务（按需启用）', NULL, 2),
('group-fin', 'group', '集团财务', 'opt', 1, 'led', '多组织账务与合并（按需启用）', NULL, 1),
('consolidation', 'group', '合并报表', 'opt', 1, 'rpt', '报表合并与抵消分录（按需启用）', NULL, 2),
('group-budget', 'group', '集团预算', 'opt', 1, 'rpt', '集团预算下达与汇总（按需启用）', NULL, 3),
('hr-base', 'hr', 'HR 基础设置', 'own', 1, 'cfg', '组织、职级、薪资项、考勤规则', NULL, 1),
('hr', 'hr', '人事管理', 'own', 1, 'bespoke', '员工档案、异动、在职状态', '["入 / 转 / 调 / 离申请","审批","档案更新","合同与社保","工资与考勤联动"]', 2),
('payroll', 'hr', '薪资管理', 'own', 1, 'doc', '工资核算、个税、社保与薪资分摊', '["考勤与工时归集","计件 / 计时工资核算","社保个税","复核与审批","发放与薪资分摊入成本"]', 3),
('piece-rate', 'hr', '计件工资', 'own', 1, 'doc', '按报工 / 工序计件（与车间管理联动）', NULL, 4),
('labor-contract', 'hr', '人事合同', 'own', 1, 'doc', '合同签订与到期预警', NULL, 5),
('attendance', 'hr', '考勤管理', 'own', 1, 'bespoke', '月度考勤报表、排班、双跑对账', '["考勤数据归集","异常核对与补卡","部门月报生成","双跑对账","上报与归档"]', 6),
('insurance', 'hr', '保险福利', 'own', 1, 'doc', '社保公积金与福利项目', NULL, 7),
('training', 'hr', '培训管理', 'own', 1, 'doc', '培训计划、记录与效果评估', NULL, 8),
('performance', 'hr', '绩效管理', 'own', 1, 'ana', '绩效方案、评分与结果应用', NULL, 9),
('ess', 'hr', '员工自助', 'own', 1, 'flow', '请假 / 加班 / 工资条自助', '["员工自助发起","直属上级审批","HR 复核","归档","联动考勤 / 薪资"]', 10),
('mss', 'hr', '经理自助', 'own', 1, 'ana', '部门人力看板与审批', NULL, 11),
('crm-marketing', 'crm', '营销管理', 'opt', 1, 'doc', '线索、商机、客户跟进', '["线索登记","商机跟进","报价与打样","成交转订单","客户回访"]', 1),
('service', 'crm', '服务管理', 'opt', 1, 'doc', '服务请求、派工、配件、回访', '["服务请求受理","派工与上门","配件与费用","处理与验收","满意度回访"]', 2),
('oa', 'crm', '协同办公 OA', 'opt', 1, 'doc', '公文、公告、日程、会议', NULL, 3),
('workflow', 'crm', '工作流与审批中心', 'own', 1, 'flow', '流程配置、多级审批、超时升级（本方案 P0 补）', '["流程建模","条件与审批人配置","发起与点单","多级审批 / 会签","归档与超时升级"]', 4),
('message', 'crm', '消息中心', 'own', 0, 'flow', '待办、预警、审批消息统一触达', NULL, 5),
('bi', 'bi', '管理驾驶舱', 'own', 1, 'ana', '多维分析与管理指标驾驶舱', NULL, 1),
('bi-pro', 'bi', '商业智能分析', 'own', 1, 'rpt', '自助分析、报表订阅、数据钻取', NULL, 2),
('mobile', 'bi', '移动商务', 'own', 1, 'cfg', '移动审批与查询（PDA / 手机）', NULL, 3),
('org', 'platform', '组织与权限', 'own', 0, 'bespoke', '组织树与角色权限矩阵', NULL, 1),
('perm-data', 'platform', '数据权限与字段脱敏', 'own', 0, 'cfg', '行级 / 字段级权限，工资与成本脱敏', NULL, 2),
('report-center', 'platform', '报表平台（自定义报表）', 'own', 1, 'rpt', '报表设计与取数公式（对标 UFO 报表）', NULL, 3),
('uap', 'platform', 'UAP 二次开发平台', 'opt', 1, 'cfg', '单据自定义、插件与二次开发', NULL, 4),
('iot', 'platform', '条码 / RFID 与设备接入', 'own', 1, 'cfg', 'PDA、扫码枪、打印模板', NULL, 5),
('ops', 'platform', '账套与备份运维', 'own', 0, 'cfg', '账套管理、自动备份、恢复演练', NULL, 6),
('master', 'platform', '主数据', 'own', 0, 'bespoke', '人员 / 物料 / 客户 / 供应商 统一主数据', NULL, 7),
('arch', 'platform', '平台架构与项目结构', 'own', 0, 'bespoke', '服务划分、目录骨架、接口规范、实施阶段', NULL, 8),
('custom-field', 'platform', '自由项与自定义字段', 'own', 1, 'cfg', '存货自由项、单据自定义项（对标 U8 自由项）', NULL, 9),
('ai', 'ai-native', 'AI 系统助手', 'own', 0, 'bespoke', '自然语言查询、报表解读、操作导航', NULL, 1),
('coverage', 'ai-native', 'U8 模块覆盖对照', 'own', 0, 'bespoke', 'U8 全模块与本框架逐项对照清单', NULL, 2),
('xt-agent', 'product', '在线 XT Agent', 'own', 0, 'bespoke', '内网在线智能体：问答 / 单据草稿 / 自动化任务，后期集成 Kairos Code', NULL, 1),
('plm', 'product', '产品全生命周期 PLM', 'opt', 1, 'doc', '产品数据、变更与协同（按需，通常与上游 PLM 集成）', NULL, 2),
('pdm-doc', 'product', '图文档与工艺文件', 'opt', 1, 'doc', '图纸、工艺文件、版本与发放（按需启用）', NULL, 3);

-- 本平台自有模块：AI 任务（人工确认）挂到「本期原生 AI 能力」分组
INSERT INTO sys_module (module_code, group_code, name, kind, is_u8, template, description, flow_json, sort_no) VALUES ('ai-tasks', 'ai-native', 'AI 任务（人工确认）', 'own', 0, 'bespoke', 'AI 生成的草稿在此人工确认，确认后才真正落单（R2 幂等 / R3 人工确认）', NULL, 3);

-- 为既有角色补齐模块管理权限（新角色由 DataInitializer 发放；ADMIN 持 *）
INSERT INTO sys_role_perm (role_id, perm_code)
SELECT r.id, 'module:manage'
FROM sys_role r
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_perm x WHERE x.role_id = r.id AND x.perm_code = 'module:manage'
);
