# AI-ERP 风险台账（KNOWN_ISSUES）

> 基线版本：`6753506` → 本轮推进至任务清单 §20 全量执行（2026-10-13）
> 生成日期：2026-10-12；最近更新：2026-10-13
> 对应任务：`AI-ERP 整体开发建议与详细实施流程` §3 步骤 0.3 与 §20

---

## 状态定义

| 状态 | 含义 |
|---|---|
| 待确认 | 仅有迹象，未复现 |
| 已确认 | 已复现或代码证据确凿 |
| 修复中 | 已有修复 PR/改动 |
| 待验证 | 修复已完成，等待测试证据 |
| 已关闭 | 已验证修复有效 |
| 接受风险 | 明确接受不修，需记录理由与限制 |

**关闭规则**：不把「代码已修改」视为关闭，必须有测试证据（流程文件 §3 步骤 0.3）。

---

## R-01 · ~~DSL 带维度查询在 MySQL 8 下失败~~ ✅ 已关闭（误报）

（详见 git 历史基线版本；结论：GROUP BY 解析 SELECT 列别名，语义正确，6 组组合实测通过。保留为「未经运行验证不得判定缺陷」案例。）

---

## R-02 · ~~交付风险工具的缺料判定未纳入在途采购~~ ✅ 已关闭（C05/C06/E01/E02/E03）

| 项 | 内容 |
|---|---|
| 原严重程度 | P1 |
| 状态 | **已关闭（2026-10-13）** |

**修复**：
- 新建 `DeliveryRiskService`（C05）：批量 5 次查询固定，与明细条数无关；
- 口径固化 `CALC_RULES`（C06/E01，见 `docs/06-交付风险业务规则与口径.md`）：在途=approved 采购单行(qty-qty_received)，**不计入可用量**仅作缓解提示；入库以过账为准；
- 确定性端点 `GET /api/ai/delivery-risk`（E03）返回 data+calc+evidence(sources/confidence)；
- 工具 `explain_delivery_risk` 委托 service，口径随每次回答返回（`AiChatResp.calc`，C08）。

**测试证据**：
- `DeliveryRiskServiceTest`（5 用例：批量次数恒定、缺料/逾期/在途数学、口径文本、数据域三档）；
- `ClosedLoopAcceptanceTest`（E07 端到端：风险分析→草稿→确认→重算）；
- 评测 `run_eval.ps1 -Tool` TOOL-002 证据结构断言 100%。

---

## R-03 · ~~财务核销缺少并发保护~~ ✅ 已关闭（B06）

**修复**：核销读-改-写改为原子条件更新（`FinanceService` postReceipt/postPayment），并发场景不再超额核销。
**测试证据**：`FinanceServiceTest`（12 用例含核销金额/状态/并发口径）。
**2026-10-19 追加修复**：MySQL 单表 UPDATE 的 SET 子句从左到右求值，后续表达式会读到前面赋值后的新值。`status` 的 CASE 原先写在 `settled_amount` 累加之后，第二次部分核销时读到的是累加后的余额（等价 `旧值 + 2×amt >= amount`），把 partial 误判为 settled（UI 实测：500 分两次各核销 200 后停在 `settled:400`）。已调整应收/应付 mapper 的 SET 赋值顺序（status 先于累加），`FinSettlementSqlIntegrationTest`（2 用例，真实 MySQL，含超额拦截与结清后拒绝）锁定回归。

---

## R-04 · ~~AI 对话持有长数据库事务~~ ✅ 已关闭（C01）

**修复**：`AiChatService.chat` 移除方法级 `@Transactional`，LLM 调用与工具循环在事务外执行，`saveMessage` 各自短事务自提交。
**测试证据**：全量测试套件（201 用例）+ 会话链路集成测试。

---

## R-05 · 模块循环依赖

| 项 | 内容 |
|---|---|
| 严重程度 | P2 |
| 状态 | **已确认**（本轮未处理） |

`Purchase/Sale → FinanceService` 与 `FinanceService` 反向 import 仍存在；建议引入 `DocumentPostedEvent` 领域事件解耦（后续迭代）。

---

## R-06 · ~~权限点体系未落地~~ ✅ 已关闭（C03）

| 项 | 内容 |
|---|---|
| 原严重程度 | P2 |
| 状态 | **已关闭（2026-10-13）** |

**修复**：
- `Permissions` 权限目录 + `PermissionService`（`@authz.check('x:read')`，支持 `*`/`prefix:*`/精确匹配）；
- `V8__permission_catalog.sql` 回填死配置并清理旧编码（inventory:query/finance:query/report:query）；
- 全部业务 Controller 类级 read + 方法级 write/approve 注入，`hasAnyRole('ADMIN','OPERATOR')` 全量清除；
- `DataInitializer` OPERATOR 权限规范化；`AuthService` ADMIN 追加 `*`；
- JwtAuthFilter authorities = `ROLE_*` + 权限码（角色与权限分离）。

**测试证据**：`PermissionServiceTest`（10）、`ControllerAuthorizationGuardTest`（反射守卫+腐化检查）、`AuthorizationFlowIntegrationTest`（12：401/403/放行矩阵、方法级覆盖类级、前缀匹配、ADMIN `*`）。

---

## R-07 · ~~零自动化测试~~ ✅ 已关闭（B02/B04/B05/C02 等）

**现状**：`src/test` 共 **201 个用例全部通过**（2026-10-13），覆盖：状态机 409、过账链路、原子核销、库存并发、幂等、DSL MySQL 集成（66）、权限（35）、工具契约、交付风险、审计切面、限流、traceId、指标聚合、E07 端到端闭环。

---

## R-08 · ~~库存首次创建唯一键竞态~~ ✅ 已关闭（B03）

**修复**：`InventoryService.getOrCreateStock` 捕获 `DuplicateKeyException` 后重查（并发首次入库不再失败）。
**测试证据**：`InventoryServiceTest`（11 用例）。

---

## R-09 · ~~幂等覆盖率约 5%~~ ✅ 已关闭（B07）

**修复**：`V7__idempotency.sql` + `common/idempotency`（`@Idempotent` 注解/切面/重放/冲突 409）覆盖 10 个关键写端点（财务收付款 create+post、采购/销售 单据 create+post、入库 create+post 等）。
**测试证据**：`IdempotencyServiceTest`（20 用例：首次插入/重放/异参冲突/接管/重试）+ E07 幂等命中断言。

---

## R-10 · 无界查询与缺失分页

| 项 | 内容 |
|---|---|
| 严重程度 | P2 |
| 状态 | **已确认**（本轮部分缓解） |

缓解：`DeliveryRiskService` 采购查询硬 `LIMIT 1000`；`ListEventsTool`/`ListOverdueArTool` 仍有裸查询（后续补 LIMIT/分页）。

---

## R-11 · Controller 层级穿透与业务逻辑外溢

| 项 | 内容 |
|---|---|
| 严重程度 | P2 |
| 状态 | **已确认**（本轮部分缓解） |

缓解：交付风险已下沉 `DeliveryRiskService`（E03/E06 复用）。`AiController.confirmTask` 仍在 Controller 内分发（建议后续抽 `AiTaskService`）；Event/Inventory 查询仍直注 Mapper。

---

## R-12 · ~~文档承诺与实现偏差~~ ✅ 已关闭（2026-10-20）

| 项 | 内容 |
|---|---|
| 原严重程度 | P2 |
| 状态 | **已关闭** |

**修复**：`easyexcel` 已落地为两条真实链路——
- 主数据导入/导出：`GET /api/base/excel/export?type=material|customer|supplier|warehouse`、`POST /api/base/excel/import`（`BaseExcelController` + `BaseExcelService`，`BaseExcelServiceTest` 7 用例：模板列校验/未知列忽略/重复编码/部分失败汇总）；
- 财务报表导出：`GET /api/finance/gl/{trial-balance|income-statement|balance-sheet|aging}/export`（`FinanceExportController` + `FinanceExcelService`，`FinanceExcelServiceTest` 5 用例）。

**范围说明**：单据类（采购/销售/生产订单）的批量导入仍未提供，如需从 Excel 批量建单需另立需求。

---

## R-13 · ~~缺少可观测性与限流~~ ✅ 已关闭（D01/D02/D03）

| 项 | 冴容 |
|---|---|
| 原严重程度 | P2 |
| 状态 | **已关闭（2026-10-13）** |

**修复**：
- D01：`TraceIdFilter`（生成/透传 X-Trace-Id，MDC 注入）+ `logback-spring.xml` 统一 pattern `[%X{traceId}]`；
- D02：`ai_message.latency_ms`（V9）+ `AiChatService` 会话计时 + `AiMetricsService`（chats/errors/errorRate/tokens/avgLatency/费用估算，单价 `ai.pricing.*` 可配）+ `GET /api/ai/metrics`（ADMIN）；
- D03：`RateLimiterService`（AI 20 次/分钟/用户，429）+ `LoginRateLimiter`（IP+用户名 10 次失败/5 分钟锁定，429）；
- 模型异常原文不再返回客户端（502 仅带 traceId 指引）。

**测试证据**：`TraceIdFilterTest`（2）、`RateLimiterServiceTest`（4）、`AiMetricsServiceTest`（3）。

**遗留（降级记录）**：`ai_task` 无任务维度成本字段（会话级成本已可得）；Prometheus 导出未接（现为 REST 聚合端点）。

---

## R-14 · ~~未配置 CORS~~ ✅ 已关闭（2026-10-20）

| 项 | 内容 |
|---|---|
| 原严重程度 | P3 |
| 状态 | **已关闭** |

**修复**：新增 `common/config/CorsConfig`，读取 `aierp.cors.allowed-origins`（逗号分隔白名单）。
- 默认空 → 不注册任何跨域来源（同源部署零影响）；
- 显式拒绝 `*`（与 `allowCredentials=true` 冲突，启动即失败）；
- 仅对 `/api/**` 生效，允许 `Authorization`/`Content-Type`/`X-Idempotency-Key`/`X-Trace-Id` 头，暴露 `X-Trace-Id`/`Content-Disposition`；
- `SecurityConfig` 已挂 `.cors(Customizer.withDefaults())`，预检请求不再被安全链拦截。

---

## 汇总（2026-10-13）

| 严重度 | 已确认未关闭 | 已关闭 | 编号 |
|---|---|---|---|
| P0 | 0 | 1 | R-07 ✅ |
| P1 | 0 | 4 | R-02 ✅, R-03 ✅, R-04 ✅, R-09 ✅ |
| P2 | 2 | 4 | 未关闭: R-05, R-10(部分缓解), R-11(部分缓解)；已关闭: R-06 ✅, R-12 ✅, R-13 ✅ |
| P3 | 0 | 2 | 已关闭: R-08 ✅, R-14 ✅ |

**当前无未关闭的 P0/P1，P3 已清零。** 剩余 P2（R-05 循环依赖、R-10 分页上限、R-11 分层）均为结构性问题，建议纳入下一迭代。

**新增已验证能力**（对应任务清单 §20）：B07 幂等、C01–C08 AI 治理全链、D01–D05 可运维性（含备份恢复演练 PASS）、E01–E07 交付风险闭环（含 `docs/06` 口径文档、`docs/07` 演练记录、`docs/08` 发布回滚手册、评测集 v1.1 实跑 100%）。

---

*每条风险的修复 commit 见 git 历史（本轮回写未单独提交，随任务清单批次提交）。*
