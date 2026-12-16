# AI-ERP 功能追踪矩阵（FEATURE_TRACEABILITY）

> 基线版本：`6753506` → 任务清单 §20 全量执行后（2026-10-13）；2026-10-15 增补用户自定义表格视图（P0）与用户自定义列「添加列」（P0）；2026-10-16 增补模块注册表（V12）、财务闭环 P1（V13）、库存与供应链深化 P2（V14）；2026-10-19 增补菜单全量重组（V15）与行业化模块框架（V16，30 行业模块包）与 AI Agent 授权机制（V17，Phase C）与贾维斯主动建议/企业微信/SSE 语音流（V18，Phase D）；2026-10-20 增补生产制造 V19 / CRM V20 / HR V21 / CORS（R-14 关闭）；2026-10-21 增补 P4b 平台化收尾（打印模板 V26 核验在库、事件订阅与消费重试 V31、结构化意图）
> 生成日期：2026-10-12；最近更新：2026-10-21
> 对应任务：`AI-ERP 整体开发建议与详细实施流程` §3 步骤 0.1

---

## 图例

| 状态 | 含义 |
|---|---|
| ✅ 已实现 | 代码存在**且**有运行证据（接口/测试通过） |
| ⚠️ 部分实现 | 代码存在但功能不完整、或未经运行验证 |
| ❌ 未实现 | 文档有承诺但代码不存在 |
| 🚧 待验证 | 代码存在但缺少运行证据 |

**规则**：未经核实的功能不得标为「已实现」（流程文件 §3 步骤 0.1 验收标准）。

---

## 1. 系统与认证

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 健康检查 | `GET /api/health` | 运行时 | ✅ |
| 当前用户 | `GET /api/me` | 运行时 | ✅ |
| 账号密码登录 | `POST /api/auth/login` | 回归脚本 | ✅ |
| 登录失败限流（IP+用户名，10次/5分钟→429） | `LoginRateLimiter` | `RateLimiterServiceTest` | ✅ D03 |
| 令牌刷新 | `POST /api/auth/refresh` | 手工 | ⚠️ 无自动化 |
| 修改密码 / 首次强制改密 | `POST /api/auth/change-password` | 手工 | ✅ |
| JWT 认证过滤器 | `common/security/JwtAuthFilter` | 回归 21/21 | ✅ |
| 启动期密钥校验 | `RequiredSecretsValidator` | 手工（无密钥启动拒绝） | ✅ |
| 细粒度权限（`@authz.check` + `PermissionService`） | `common/security` | `PermissionServiceTest`(10)+`AuthorizationFlowIntegrationTest`(12) | ✅ C03 |
| CORS | `CorsConfig`（`/api/**`，`aierp.cors.allowed-origins` 白名单，显式拒绝 `*`） | `CorsConfigTest`(3) | ✅ R-14 已关闭 |
| Token 吊销 | `/api/auth/logout` 将 jti 写入黑名单；过滤器拦截已吊销 token 返回 401 | `JwtAuthFilterBlacklistTest`(3) | ✅ |

## 2. 用户 / 角色 / 组织

| 功能 | 端点 | 测试 | 状态 |
|---|---|---|---|
| 用户列表/新增/删除/重置密码 | `/api/system/user` | 回归 403/200 | ✅ |
| 角色列表/新增/删除/授权 | `/api/system/role` | 回归 | ✅ |
| 组织树 / 新增 / 删除 | `/api/system/org` | 回归 | ✅ |
| 权限目录落库 + 消费 | `V8__permission_catalog.sql`、`Permissions` | 守卫+集成测试 | ✅ C03 |

## 3. 主数据

| 功能 | 端点 | 状态 |
|---|---|---|
| 物料/客户/供应商/仓库/分类/计量单位 | `/api/base/*` | ✅ |
| 会计科目（树） | `/api/base/account` | ⚠️ 未实测 |
| Excel 导入/导出（物料/客户/供应商/仓库） | `/api/base/excel/export`、`/api/base/excel/import` | ✅ R-12 已关闭（`BaseExcelServiceTest` 7） |

## 4. 采购

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 采购订单 CRUD + submit/approve/close | `/api/purchase/order` | P2 手工 | ✅ |
| 入库单创建 + 过账（幂等） | `/api/purchase/receipt` | 手工+B07 | ✅ |
| 入库过账 → 自动生成应付 | `FinanceService.createPayableFromReceipt` | P4 手工 | ✅ |
| 采购退货单（草稿→过账出库，不退财务） | `/api/purchase/return`（`PurchaseReturnService`+`V14`） | `PurchaseReturnServiceTest`(6)+smoke | ✅ P2 |
| 采购草稿（AI 工具 R2，幂等） | `CreatePurchaseDraftTool` | E07+幂等测试 | ✅ B07/E04 |

## 5. 销售

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 销售订单 CRUD + 状态机 | `/api/sale/order` | 手工 | ✅ |
| 出库单创建 + 过账（幂等） | `/api/sale/delivery` | 手工+B07 | ✅ |
| 出库过账 → 自动生成应收 | `FinanceService.createReceivableFromDelivery` | P4 手工 | ✅ |
| 销售退货单（草稿→过账入库，按当前移动平均核算，不追溯原单） | `/api/sale/return`（`SaleReturnService`+`V14`） | `SaleReturnServiceTest`(7)+smoke | ✅ P2 |
| 移动平均成本结转 | `InventoryService.stockOut` | `InventoryServiceTest`(15) | ✅ |
| 交付风险分析（确定性，含在途口径） | `DeliveryRiskService` + `GET /api/ai/delivery-risk` | `DeliveryRiskServiceTest`(5)+E07+评测 | ✅ C05/E01/E02/E03 |
| 交付风险口径文档 | `docs/06-交付风险业务规则与口径.md` | — | ✅ E01 |

## 6. 库存

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 现存量查询 / 入出库 / 成本 | `InventoryService` | 含并发首次入库竞态修复（B03） | ✅ |
| 库存流水 `inv_movement`（含批次登记 batch_no） | `V14` 增列 | `InventoryServiceTest`+smoke（B-SMOKE 落流水） | ✅ P2 |
| 库存调拨（草稿→过账，源仓移动平均成本结转，同仓 400/不足 409/删草稿） | `/api/inventory/transfer`（`TransferService`+`V14`） | `TransferServiceTest`(8)+smoke | ✅ P2 |
| 库存盘点（建单快照 bookQty→过账按差异调整，盘盈按现均成本） | `/api/inventory/stocktake`（`StocktakeService`+`V14`） | `StocktakeServiceTest`(6)+smoke | ✅ P2 |
| 安全库存预警（现存量<安全库存清单，gap） | `GET /api/inventory/alerts` | `InventoryServiceTest`+smoke | ✅ P2 |
| 月度加权平均报表（期初+入出汇总，加权单价，仅报表不改账） | `GET /api/inventory/monthly-weighted` | `InventoryServiceTest`+smoke（含非法期间 400） | ✅ P2 |
| 库存-流水对账任务 | `GET /api/inventory/reconcile`（ADMIN） | 实机实测（账实一致返回空） | ✅ B04 |

## 7. 财务

| 功能 | 端点 | 测试 | 状态 |
|---|---|---|---|
| 应收/应付分页、超期查询 | `/api/finance/receivable`、`payable` | P4 手工 | ✅ |
| 收付款单 CRUD + 过账（幂等） | `/api/finance/receipt`、`payment` | 手工+B07 | ✅ |
| 核销（原子条件更新；SET 求值顺序修复：partial 累计不再误判 settled） | `FinanceService.postReceipt/postPayment` | `FinanceServiceTest`(12)+`FinSettlementSqlIntegrationTest`(2，真 MySQL) | ✅ B06 |
| 收付款 UI（收款/付款双 tab、状态徽标、明细弹窗、登记→提交→审核→过账、核销明细勾选与提示） | `console.html#finPayTab`、`loadPayDocs/payAct` | `ui-smoke-fininv`(16 项浏览器实测，含 AR partial 核对) | ✅ 2026-10-19 |
| 总账凭证（建/查/过账/删，借贷平衡/明细科目校验，草稿状态机） | `/api/finance/gl/voucher*`（`GlService`+`V13`） | `GlServiceTest`(11)+实机 smoke | ✅ |
| 财务报表（试算平衡/利润表/资产负债表，基于已过账凭证实时汇总） | `GET /api/finance/gl/trial-balance`、`income-statement`、`balance-sheet` | 同上+smoke balanced | ✅ |
| 账龄分析（应收/应付，5 档 buckets） | `GET /api/finance/gl/aging` | `GlServiceTest`+smoke | ✅ |
| 发票台账（销项/进项，服务端算税额，登记后不可删） | `/api/finance/invoice*`（`FinInvoiceService`+`V13`） | `FinInvoiceServiceTest`(4)+smoke | ✅ |
| 订单价税分离（含税总额按税率拆 net/tax） | `TaxSplit`+`sal_order`/`pur_order` 增列（`V13`） | `GlServiceTest`+smoke 113→100+13 | ✅ |
| 超期查询分页 | — | — | ⚠️ 无 LIMIT（R-10 部分缓解） |

## 8. 业务事件

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 事件流（游标分页） | `GET /api/events` | — | ✅ |
| 事件订阅与投递重试 | `EventSubscriptionService`（V31）：订阅 CRUD；`EventPublisher` 事务内注册投递记录、afterCommit 首次投递、失败指数退避 1/5/15/60/360 分钟、`EventDeliveryRetryJob` 60s 重扫、超 `max_attempts` 进死信、手动重试、HMAC-SHA256 签名；`/api/events/subscriptions`+`/api/events/subscriptions/{id}`+`/api/events/deliveries`+`/api/events/deliveries/{id}/retry`+`/api/events/deliveries/stats` | `EventSubscriptionServiceTest`(10)+`EventDeliveryFlowIntegrationTest`(5)+smoke | ✅ P4b |

## 9. AI 应用层

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 场景/工具清单 | `/api/ai/scenarios`、`/tools` | 运行时+评测 | ✅ |
| 工具契约（R0–R4/权限/超时/幂等/人工确认） | `ToolSpec`+`ToolRegistry` | `ToolSpecValidationTest`(11)+评测 TOOL-001 | ✅ C04 |
| AI 对话（事务已剥离、限流 20/min、traceId、calc 随答返回） | `POST /api/ai/chat` | 集成测试 | ✅ C01/C08/D01/D03 |
| DSL 直测 + 白名单 | `/api/ai/dsl/execute`、`DslValidator` | 回归+`DslMySqlIntegrationTest`(66) | ✅ C02 |
| 工具：query_metrics / list_events / list_overdue_ar | `ai/tool/` | 评测 | ✅ |
| 工具：explain_delivery_risk（委托确定性服务） | `ExplainDeliveryRiskTool` | E07+评测 | ✅ C05/C06 |
| 工具：create_purchase_draft（R2 草稿，幂等，resultDoc 含 taskId） | `CreatePurchaseDraftTool` | E07+幂等 | ✅ |
| 工具：submit_purchase_order（R3 高风险写，强制人工确认不可放开） | `SubmitPurchaseOrderTool`+`ToolSpec.writeWithApproval` | `ToolSpecValidationTest`+`AgentAuthorizationFlowIntegrationTest` | ✅ C(Phase C) |
| Agent 授权机制（用户×工具：禁用/二次确认/金额上限/日限额；只收紧不放大 RBAC） | `/api/ai/agent/*`（`AiAgentService`+`V17`） | `AiAgentServiceTest`(16)+smoke 29 项 | ✅ Phase C |
| Agent 待确认队列（R3/授权触发→queued→confirm 以确认人身份执行/reject） | `AiAgentService.confirm/reject`+`ai_agent_action` | `AgentAuthorizationFlowIntegrationTest`(4) | ✅ Phase C |
| Agent 动作审计（executed/blocked/queued/failed/rejected + 参数/结果/耗时/决策人） | `ai_agent_action`+`AuditTrailAspect` 新切点 | 同上 | ✅ Phase C |
| 人工确认 + 确认后重算风险 | `AiController.confirmTask`（审计切面+`deliveryRiskAfter`） | `AuditTrailAspectTest`(4)+E07 | ✅ E05/E06 |
| 操作审计留痕 | `AuditTrailAspect`（transition/post/confirm/tool） | 同上+E07 断言 | ✅ E05 |
| 交付风险确定性端点（证据/口径） | `GET /api/ai/delivery-risk` | 评测 TOOL-002 | ✅ E03 |
| AI 指标（延迟/Token/费用/错误率） | `AiMetricsService`+`GET /api/ai/metrics`（ADMIN） | `AiMetricsServiceTest`(3) | ✅ D02 |
| 离线评测（DSL 金标准 + -Tool 契约 + -Chat） | `ai_eval_set.json`(v1.1)+`run_eval.ps1` | 实跑 35 通过/0 失败 | ✅ C07 |
| 端到端闭环验收（风险→草稿→确认→重算→审计→幂等→409） | `ClosedLoopAcceptanceTest` | 通过 | ✅ E07 |
| 语音：经营日报文案 | `GET /api/ai/voice-summary` | 运行时 | ✅ |
| 语音：ASR/TTS | `miniapp/pages/ai/ai.vue` | — | 🚧 需真机 |
| 语音：SSE 流式对话（meta→delta→done；无工具调用；无密钥降级 502；跨线程捕获用户） | `AiVoiceService`+`POST /api/ai/chat/stream` | `AiVoiceServiceTest`(6)+smoke | ✅ Phase D3 |
| 主动建议引擎（5 确定性规则：安全库存/交付风险/应收超期/应付到期/呆滞库存；dedup_key 同日去重；定时 08:05 + 手动扫描） | `SuggestionService`+`SuggestionScanJob`+`V18`+`/api/ai/suggestions/*` | `SuggestionServiceTest`(6)+`SuggestionApiIntegrationTest`(2)+smoke | ✅ Phase D1 |
| 企业微信机器人（回调加解密/签名校验/关键词路由回复；建议摘要 webhook 推送置 pushed_at） | `module.wecom`+`/api/wecom/*` | `WeComCryptoTest`(6)+`WeComIntegrationTest`(8)+smoke | ✅ Phase D2 |
| Excel 报表下载（试算平衡/利润表/资产负债表/账龄） | `/api/finance/gl/*/export` | `FinanceExcelServiceTest`(5) | ✅ R-12 已关闭 |
| 结构化意图（意图/实体/缺失槽位/建议工具） | `IntentParser`（15 意图确定性中文规则，无 LLM/DB 依赖）+`POST /api/ai/intent/parse`（`ai:use`）+控制台「结构化意图解析」卡片 | `IntentParserTest`(23)+`IntentApiIntegrationTest`(4)+smoke | ✅ P4b |
| 任务维度成本 | `ai_task` 无成本字段 | — | ⚠️ 会话级已可得（R-13 遗留） |

## 10. 微信小程序

| 功能 | 状态 |
|---|---|
| 微信登录（mock 验证）/ 绑定审批（11 项实测） | ✅ |
| 真实 code2session / 四页面真机构建 / 订阅消息 | 🚧/❌ 同基线 |

## 11. 经营控制台

| 功能 | 代码/位置 | 测试 | 状态 |
|---|---|---|---|
| 经营总览工作台（V18.1 并入控制台首页 pane-home：8 KPI 卡 / 待办 tiles（建议·待确认动作·待确认任务·超期应收·待审绑定）/ 近 7 天手绘 SVG 趋势 / 客户排行 / 超期应收明细 / 绑定审批（admin）/ 快捷操作；`dashboard.html` 改为重定向 stub） | `static/console.html` `pane-home`+`loadHome()` + DashboardController | 接口层 smoke 全过 + 8 个 home API 实测 200 + JS 语法校验 | ✅ |
| 业务控制台（登录/单据 CRUD+审批/AI 对话/AI 任务确认） | `static/console.html` | E2E 实测 | ✅ |
| 用户自定义表格视图 API（列显示/顺序/宽度/密度/每页/多视图/默认回退，权限 `viewpref:use`） | `TableColumnRegistry`+`ViewPrefService`+`V10`+`/api/system/view-prefs/*` | `ViewPrefServiceTest`(11)+接口实测 12 项 | ✅ |
| 用户自定义列「＋添加列」（文本/数字/日期/是否/下拉，必填/默认值，选项与类型校验；列不够可加列，与视图联动，删除后历史值保留） | `CustomFieldService`+`SysCustomField`+`V11`+`/api/system/custom-fields/*` | `CustomFieldServiceTest`(7)+接口实测 | ✅ |
| 模块注册表（全量框架菜单 15 组 / 113 模块入库；模块与分组均可改名，custom_name 优先展示；导航显隐开关；搜索/折叠；未开发模块通用落地页；已实现模块直达） | `ModuleRegistryService`+`SysModule`/`SysModuleGroup`+`V12`+`/api/system/modules/*`（权限 `module:manage`） | `ModuleRegistryServiceTest`(7)+接口实测 | ✅ |
| 菜单全量重组 + 去 U8（V15：`is_u8`→`is_std`；15 分组重排归位；113 模块归组；全站零 U8 品牌） | `V15__menu_replan.sql`+`SysModule.isStd`+tree 输出 `std` | 实机 smoke（树 45 组 / 294 模块、零 U8 引用） | ✅ P3 |
| 行业化模块框架（V16：30 行业字典 / 30 行业分组 / 180 行业模块 / 行业方案中心入口；启用行业联动分组与模块可见性；自定义模块增删 cm-XXXX） | `IndustryService`/`IndustryController`+`ModuleRegistryService.createCustom|deleteCustom`+`SysIndustry`+`V16`+`/api/system/industries/*` | `IndustryServiceTest`(3)+`ModuleRegistryServiceTest`(11)+smoke 29 项 | ✅ P3 |
| 行业方案中心（控制台 pane-industry：行业卡片网格/分类筛选/启停/模块清单/自定义模块管理弹窗） | `static/console.html` `pane-industry`+`moduleCreateOverlay` | 接口层 smoke 全过 + **浏览器点击实测**（`ui-smoke-panes.js`：30 卡渲染/清单展开/自定义 tab 自动加载/新建弹窗开合） | ✅ P3 |
| Agent 控制台（pane-ai「Agent 控制台」卡片：待确认动作/工具授权/动作审计三 tab；确认/拒绝/授权编辑） | `static/console.html` `pane-ai`+`loadAgent()` | 接口层 smoke + **浏览器点击实测**（`ui-smoke-panes.js`：授权 6 行/待确认/动作审计/授权三 tab 切换） | ✅ Phase C |
| 经营建议卡片（pane-ai：立即扫描/推送企业微信/已读/忽略；未读数徽标；severity 色标） | `static/console.html`+`loadSuggestions()`/`renderSuggestions()` | 接口层 smoke 全过 + **浏览器点击实测**（`ui-smoke-panes.js`：建议卡渲染/已读徽标/立即扫描 toast） | ✅ Phase D |
| 语音输入/播报（pane-ai 对话区：🎙 Web Speech ASR → `sendChatStream` SSE 逐段渲染；播报开关 speechSynthesis） | `static/console.html`+`startVoice()`/`sendChatStream()`/`speakAnswer()` | SSE 端点 smoke + **浏览器点击实测**（`ui-smoke-panes.js`：🎙 录音态/播报开关 toast） | ✅ Phase D（ASR 真机仍需验证） |
| 财务中心（总账凭证/发票/报表·账龄三 tab；订单弹窗税率→价税分离；gl/invoice/ar/ap 菜单直达） | `static/console.html` `pane-finance` | 实机 smoke 财务全链路（接口层） | ✅ |
| 库存中心（调拨/盘点/销退/购退/安全库存/月加权六 tab；新建弹窗+过账/删除/查看；库/物料/客户/供应商下拉） | `static/console.html` `pane-inventory` | 实机 smoke P2 全链路（接口层）+JS 语法校验 | ✅ P2 |
| 控制台列设置抽屉 / ＋添加列表单 / 视图切换 / 自动保存（localStorage 首屏缓存 + 服务不可用降级） | `static/console.html` | **浏览器点击实测**（`ui-smoke-views.js`：抽屉开合/列显隐/添加列/每页 20/关闭；配置落 localStorage） | ✅ |
| 数字员工中心 | `/api/ai/bot` CRUD + 手动触发 + 执行记录 | `AiBotServiceTest`(4) | ✅ |

## 12. 生产制造（V19 / P3b）

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| BOM 建档/改版/启用停用/删除（启用新版自动停用旧版） | `/api/mfg/bom` | `BomServiceTest`(6) | ✅ |
| BOM 多层展开（损耗率、循环检测、最大 8 层） | `GET /api/mfg/bom/explode` | `BomServiceTest` | ✅ |
| 生产订单（按 BOM 自动展开用料；下达/关闭/取消） | `/api/mfg/order` | `MfgOrderServiceTest`(7) | ✅ |
| 领料/退料过账（扣减库存、累计已领、退料按最近领料成本回库） | `/api/mfg/issue` | `MfgIssueServiceTest`(5) | ✅ |
| 完工入库（按材料成本分摊，末批吸收尾差） | `/api/mfg/completion` | `MfgCompletionServiceTest`(3) | ✅ |
| 简易 MRP（毛需求−库存−在途−在产；一层 BOM 展开） | `GET /api/mfg/mrp` | API smoke | ✅ |

## 13. 客户协同（V20 / P4-CRM）

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 商机（单向前进状态机 new→qualify→proposal→negotiation→won/lost，lost 可回 new） | `/api/crm/opportunity`、`/{id}/stage` | `CrmServiceTest`(9) | ✅ |
| 跟进记录（按客户/商机过滤，下次动作与日期） | `/api/crm/follow` | `CrmServiceTest` | ✅ |
| 合同（draft→active→completed/terminated） | `/api/crm/contract` | `CrmServiceTest` | ✅ |
| 销售漏斗（六阶段数量与金额） | `GET /api/crm/funnel` | `CrmServiceTest` | ✅ |

## 14. 人力资源（V21 / P4-HR）

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| 部门树（父子层级、启用停用） | `/api/hr/department` | `HrServiceTest`(7) | ✅ |
| 员工档案（工号唯一、离职登记、按部门/关键字过滤） | `/api/hr/employee` | `HrServiceTest` | ✅ |
| 月度工资（应发=基本+奖金，实发=应发−扣款−社保；期间唯一；draft→confirmed→paid） | `/api/hr/payroll`、`/generate`、`/{id}/confirm`、`/{id}/pay` | `HrServiceTest` | ✅ |
| 工资汇总（人数/应发/实发/社保合计） | `GET /api/hr/payroll/summary` | `HrServiceTest` | ✅ |

## 15. 平台化能力（V22–V25）

| 功能 | 端点 / 代码 | 测试 | 状态 |
|---|---|---|---|
| Token 吊销（JWT 黑名单） | `/api/auth/logout` + `JwtAuthFilter` 拦截 | `JwtAuthFilterBlacklistTest`(3) | ✅ V22 |
| 消息与预警中心 | `/api/notification` + `NotificationScanJob` | `NotificationServiceTest`(4) | ✅ V23 |
| 审批流引擎 | `/api/approval/process`、`/start`、`/task/{id}` | `ApprovalServiceTest`(5) | ✅ V24 |
| 数字员工中心 | `/api/ai/bot` + 手动触发 | `AiBotServiceTest`(4) | ✅ V25 |

## 16. 工程与运维

| 功能 | 位置 | 测试/证据 | 状态 |
|---|---|---|---|
| 版本控制 | Git `main` | — | ✅ |
| 一键启动 / 构建 / 环境模板 | `scripts/start-dev.ps1`、`build.ps1`、`.env.example` | — | ✅ |
| 权限矩阵回归 | `scripts/run_security_regression.ps1` | 21/21 | ✅ |
| CI 流水线（迁移版本断言） | `.github/workflows/ci.yml`（断言 V18） | — | ✅ |
| **自动化测试** | `src/test` | **330/330 通过**（2026-10-19，含 `FinSettlementSqlIntegrationTest`） | ✅ B02/B04/B05 等 |
| 幂等框架（注解/切面/重放/冲突） | `common/idempotency`+`V7` | 20 用例+10 端点 | ✅ B07 |
| traceId 贯穿 + 结构化日志 | `TraceIdFilter`+`logback-spring.xml` | `TraceIdFilterTest`(2) | ✅ D01 |
| 模型延迟/Token/费用指标 | `AiMetricsService`+V9 | 3 用例 | ✅ D02 |
| 登录/AI 限流 | `LoginRateLimiter`/`RateLimiterService` | 4 用例 | ✅ D03 |
| 备份 + 恢复演练（真实执行 PASS） | `scripts/backup.ps1`、`restore-drill.ps1` | `docs/07` 演练记录（9 表 OK） | ✅ D04 |
| 发布/回滚/故障手册 | `docs/08-发布回滚与故障处理手册.md` | — | ✅ D05 |

---

## 17. 统计

| 状态 | 变化 |
|---|---|
| ✅ 已实现 | 2026-10-21 +2（事件订阅与消费重试 V31、结构化意图；打印模板 V26 经核验已在库）；2026-10-20 +3 业务线（生产制造 V19 六能力 / CRM V20 四能力 / HR V21 四能力）+2（CORS、Excel 导入导出与报表下载）；2026-10-19 +7（控制台首页工作台 V18.1 + 行业中心/Agent 控制台/建议卡/语音/列设置/财务库存逐 tab 浏览器实测通过）；本轮 +25 项（C01–C08、D01–D05、E01–E07 及 B07/测试等）；2026-10-15 +2（视图偏好 API V10、用户自定义列 V11）；2026-10-16 +3（模块注册表 V12、财务闭环 P1 V13、库存与供应链深化 P2 V14）；2026-10-19 +2（菜单重组 V15、行业化框架 V16）+4（Phase C：R3 工具/授权机制/待确认队列/动作审计）+3（Phase D：建议引擎/企业微信机器人/SSE 语音流） |
| ⚠️ 部分实现 | 4（令牌刷新、会计科目、超期分页、任务成本） |
| 🚧 待验证 | 2（ASR/TTS 真机、小程序构建；console 全部 pane 页（含财务/库存逐 tab/行业/Agent/建议/语音/列设置）均已浏览器点击实测） |
| ❌ 未实现 | 0（结构化意图、事件订阅消费重试本轮已交付转 ✅；CORS 亦已于 2026-10-20 关闭 R-14） |

**端点总数**：319（Controller 注解实测，2026-10-21 复测；V19–V21 新增 `/api/mfg/*` 26 + `/api/crm/*` 17 + `/api/hr/*` 17，P4b 平台化各期 V22–V31（Token 吊销/消息中心/审批流/数字员工/打印模板/AI 模型设置/质检与台账/事件订阅/意图解析）累计 +78，其中 `/api/events/subscriptions|deliveries*` 7 + `/api/ai/intent/parse` 1；2026-10-15 `/api/system/view-prefs/*` 6 个、`/api/system/custom-fields/*` 4 个；2026-10-16 `/api/system/modules/*` 5 个、`/api/finance/gl/*` 9 个、`/api/finance/invoice/*` 4 个；P2：`/api/inventory/transfer` 5 + `/api/inventory/stocktake` 5 + `/api/sale/return` 5 + `/api/purchase/return` 5 + `/api/inventory/alerts|monthly-weighted` 2；P3：`/api/system/modules/custom|POST|DELETE` 3 + `/api/system/industries/*` 2；Phase C：`/api/ai/agent/*` 5；Phase D：`/api/ai/suggestions/*` 5 + `/api/wecom/*` 4 + `/api/ai/chat/stream` 1）

**任务清单 §20 覆盖**：A01–A06 ✅ / B01–B08 ✅ / C01–C08 ✅ / D01–D05 ✅ / E01–E07 ✅

**残留未实现项**（详见 `KNOWN_ISSUES.md`）为 R-05/R-10/R-11（均为 P2 结构性问题），无未关闭 P0/P1，P3 已清零。

**模块完整性对账**：见 `docs/ERP_MODULE_MAP.md`（对标用友 U8 的模块差距矩阵与 P1–P4 建设路线）。

---

*对应 `KNOWN_ISSUES.md`。状态变更均有测试或运行证据。*
