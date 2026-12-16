package com.aierp.module.ai.controller;

import com.aierp.common.doc.DocStateMachine;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.ai.dto.AgentGrantReq;
import com.aierp.module.ai.dto.AiChatReq;
import com.aierp.module.ai.dto.AiChatResp;
import com.aierp.module.ai.dto.IntentParseReq;
import com.aierp.module.ai.dsl.DslExecutor;
import com.aierp.module.ai.dsl.DslValidator;
import com.aierp.module.ai.entity.AiAgentActionEntity;
import com.aierp.module.ai.entity.AiTaskEntity;
import com.aierp.module.ai.intent.IntentParser;
import com.aierp.module.ai.intent.StructuredIntent;
import com.aierp.module.ai.mapper.AiTaskMapper;
import com.aierp.module.ai.scenario.AiScenario;
import com.aierp.module.ai.scenario.ScenarioRegistry;
import com.aierp.module.ai.service.AiAgentService;
import com.aierp.module.ai.service.AiChatService;
import com.aierp.module.ai.tool.ToolSpec;
import com.aierp.module.ai.tool.ToolRegistry;
import com.aierp.module.purchase.service.PurchaseService;
import com.aierp.module.system.entity.SysRole;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.entity.SysUserRole;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "AI 助手")
@RestController
@RequestMapping("/api/ai")
@PreAuthorize("@authz.check('ai:use')")
public class AiController {

    private final AiChatService chatService;
    private final ScenarioRegistry scenarioRegistry;
    private final ToolRegistry toolRegistry;
    private final AiTaskMapper taskMapper;
    private final PurchaseService purchaseService;
    private final DslValidator dslValidator;
    private final DslExecutor dslExecutor;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final com.aierp.module.ai.service.VoiceSummaryService voiceSummaryService;
    private final com.aierp.module.ai.service.DeliveryRiskService deliveryRiskService;
    private final com.aierp.module.ai.service.AiMetricsService aiMetricsService;
    private final AiAgentService agentService;
    private final com.aierp.module.ai.service.AiVoiceService voiceService;
    private final IntentParser intentParser;

    public AiController(AiChatService chatService, ScenarioRegistry scenarioRegistry,
                        ToolRegistry toolRegistry, AiTaskMapper taskMapper, PurchaseService purchaseService,
                        DslValidator dslValidator, DslExecutor dslExecutor,
                        SysUserMapper userMapper, SysUserRoleMapper userRoleMapper, SysRoleMapper roleMapper,
                        com.aierp.module.ai.service.VoiceSummaryService voiceSummaryService,
                        com.aierp.module.ai.service.DeliveryRiskService deliveryRiskService,
                        com.aierp.module.ai.service.AiMetricsService aiMetricsService,
                        AiAgentService agentService,
                        com.aierp.module.ai.service.AiVoiceService voiceService,
                        IntentParser intentParser) {
        this.chatService = chatService;
        this.scenarioRegistry = scenarioRegistry;
        this.toolRegistry = toolRegistry;
        this.taskMapper = taskMapper;
        this.purchaseService = purchaseService;
        this.dslValidator = dslValidator;
        this.dslExecutor = dslExecutor;
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.voiceSummaryService = voiceSummaryService;
        this.deliveryRiskService = deliveryRiskService;
        this.aiMetricsService = aiMetricsService;
        this.agentService = agentService;
        this.voiceService = voiceService;
        this.intentParser = intentParser;
    }

    /**
     * 结构化意图解析（P4b）：把自然语言解析为 意图 + 实体 + 缺失项 + 建议工具，
     * 供控制台 AI 面板预览与对话链路意图路由。确定性规则，不调用 LLM。
     */
    @PostMapping("/intent/parse")
    public ApiResponse<StructuredIntent> parseIntent(@Valid @RequestBody IntentParseReq req) {
        return ApiResponse.ok(intentParser.parse(req.getText()));
    }

    @GetMapping("/scenarios")
    public ApiResponse<List<Map<String, Object>>> scenarios() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (AiScenario s : scenarioRegistry.all()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", s.code());
            m.put("name", s.name());
            m.put("tools", s.allowedTools());
            list.add(m);
        }
        return ApiResponse.ok(list);
    }

    @GetMapping("/tools")
    public ApiResponse<List<Map<String, Object>>> tools() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (String name : toolRegistry.names()) {
            ToolSpec spec = toolRegistry.spec(name);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", spec.getName());
            m.put("description", spec.getDescription());
            m.put("version", spec.getVersion());
            m.put("riskLevel", spec.getRiskLevel());
            m.put("riskLabel", "R" + spec.getRiskLevel());
            m.put("writeMode", spec.getWriteMode());
            m.put("requiresHumanApproval", spec.isRequiresHumanApproval());
            m.put("idempotencySupported", spec.isIdempotencySupported());
            m.put("requiredPermissions", spec.getRequiredPermissions());
            m.put("timeoutMs", spec.getTimeoutMs());
            list.add(m);
        }
        return ApiResponse.ok(list);
    }

    @PostMapping("/chat")
    public ApiResponse<AiChatResp> chat(@Valid @RequestBody AiChatReq req) {
        return ApiResponse.ok(chatService.chat(req));
    }

    /**
     * D3：语音通道——SSE 流式对话（meta → delta* → done/error）。
     * 无工具调用（语音播报场景）；未配置 DEEPSEEK_API_KEY 时返回 error(502)。
     */
    @PostMapping(value = "/chat/stream", produces = "text/event-stream;charset=UTF-8")
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter chatStream(
            @Valid @RequestBody AiChatReq req) {
        return voiceService.stream(req);
    }

    /**
     * E03：交付风险解释与证据展示——确定性查询（不依赖 LLM），返回数据 + 口径(calc) + 证据(sources)。
     * E06（执行后重新计算风险）复用本入口；数据域按当前用户角色解析。
     */
    @GetMapping("/delivery-risk")
    @PreAuthorize("@authz.check('sale:read')")
    public ApiResponse<Map<String, Object>> deliveryRisk(@RequestParam(required = false) Long orderId) {
        com.aierp.module.ai.service.DeliveryRiskService.Report report =
                deliveryRiskService.analyze(orderId, dslScope());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("data", report.data());
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("calc", report.calc());
        evidence.put("confidence", "high");
        evidence.put("sources", List.of(Map.of(
                "table", "sal_order+sal_order_item+inv_stock+pur_order+pur_order_item",
                "rows", report.data().path("riskOrders").asInt(),
                "asOf", LocalDateTime.now().toString())));
        out.put("evidence", evidence);
        return ApiResponse.ok(out);
    }

    /** 经营日报口播文案（供小程序 TTS 播报，不依赖 LLM） */
    @GetMapping("/voice-summary")
    public ApiResponse<String> voiceSummary() {
        return ApiResponse.ok(voiceSummaryService.dailySummary());
    }

    /** D02：模型调用延迟/Token/费用/错误指标（运营视角，仅管理员） */
    @GetMapping("/metrics")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> metrics(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(aiMetricsService.metrics(days));
    }

    /**
     * DSL 直测（评测回归用）：跳过模型，直接白名单校验+参数化执行。
     */
    @PostMapping("/dsl/execute")
    public ApiResponse<com.aierp.module.ai.dsl.QueryResult> executeDsl(
            @RequestBody com.aierp.module.ai.dsl.QueryPlan plan) {
        com.aierp.module.ai.dsl.QueryPlan validated = dslValidator.validateAndParse(toJson(plan));
        return ApiResponse.ok(dslExecutor.execute(validated, dslScope()));
    }

    private String toJson(com.aierp.module.ai.dsl.QueryPlan plan) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(plan);
        } catch (Exception e) {
            throw new IllegalArgumentException(e);
        }
    }

    private com.aierp.module.ai.dsl.DslExecutor.DataScope dslScope() {
        Long userId = CurrentUser.id();
        SysUser user = userMapper.selectById(userId);
        java.util.List<Long> roleIds = userRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId))
                .stream().map(SysUserRole::getRoleId).toList();
        int scope = roleIds.isEmpty() ? 3 : roleMapper.selectBatchIds(roleIds).stream()
                .map(SysRole::getDataScope).filter(s -> s != null).min(Integer::compareTo).orElse(3);
        return new com.aierp.module.ai.dsl.DslExecutor.DataScope(scope, userId, user == null ? null : user.getDeptId());
    }

    @GetMapping("/tasks")
    public ApiResponse<Page<AiTaskEntity>> tasks(@RequestParam(defaultValue = "1") long page,
                                                 @RequestParam(defaultValue = "20") long size,
                                                 @RequestParam(required = false) String status) {
        return ApiResponse.ok(taskMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<AiTaskEntity>()
                        .eq(status != null, AiTaskEntity::getStatus, status)
                        .orderByDesc(AiTaskEntity::getId)));
    }

    /**
     * 人工确认 R2 草稿任务：draft → confirmed → 执行业务动作（订单 submit）。
     * AI 不能调用本接口（需人工在控制台/小程序操作）。
     */
    @PostMapping("/tasks/{id}/confirm")
    public ApiResponse<Map<String, Object>> confirmTask(@PathVariable Long id) {
        AiTaskEntity task = taskMapper.selectById(id);
        if (task == null) {
            return ApiResponse.fail(404, "任务不存在");
        }
        if (!"draft".equals(task.getStatus())) {
            return ApiResponse.fail(409, "仅 draft 状态可确认，当前: " + task.getStatus());
        }
        Long userId = CurrentUser.id();
        Map<String, Object> result = new LinkedHashMap<>();
        if ("create_purchase_draft".equals(task.getToolName())) {
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            try {
                com.fasterxml.jackson.databind.JsonNode doc = mapper.readTree(task.getResultDoc());
                long orderId = doc.path("orderId").asLong();
                purchaseService.transition(orderId, DocStateMachine.SUBMITTED, userId);
                result.put("orderId", orderId);
                result.put("docNo", doc.path("docNo").asText());
                result.put("newStatus", DocStateMachine.SUBMITTED);
            } catch (com.aierp.common.exception.BizException e) {
                task.setStatus("failed");
                taskMapper.updateById(task);
                return ApiResponse.fail(e.getCode(), e.getMessage());
            } catch (Exception e) {
                task.setStatus("failed");
                taskMapper.updateById(task);
                return ApiResponse.fail(500, "确认失败: " + e.getMessage());
            }
        } else {
            return ApiResponse.fail(400, "暂不支持确认的工具: " + task.getToolName());
        }
        task.setStatus("confirmed");
        task.setConfirmedBy(userId);
        task.setUpdatedAt(LocalDateTime.now());
        taskMapper.updateById(task);
        // E06：执行后重新计算交付风险（与执行前同一口径 CALC_RULES，保证可对比；
        // 无 approved 订单（404）时跳过，不影响确认结果）
        try {
            result.put("deliveryRiskAfter", deliveryRiskService.analyze(null, dslScope()).data());
        } catch (com.aierp.common.exception.BizException ignored) {
            // 无可分析订单
        }
        return ApiResponse.ok(result);
    }

    // ---------- V17 阶段 C：Agent 授权与动作 ----------

    /** Agent 工具授权目录：全部注册工具 + 我的授权（开关/二次确认/金额上限/日限额）+ 今日用量 */
    @GetMapping("/agent/catalog")
    public ApiResponse<List<Map<String, Object>>> agentCatalog() {
        return ApiResponse.ok(agentService.catalog(CurrentUser.id()));
    }

    /** 更新我的工具授权（只做收紧；RBAC 是能力上限） */
    @PutMapping("/agent/grants/{toolName}")
    public ApiResponse<Map<String, Object>> upsertAgentGrant(@PathVariable String toolName,
                                                             @RequestBody(required = false) AgentGrantReq req) {
        AgentGrantReq r = req == null ? new AgentGrantReq() : req;
        return ApiResponse.ok(agentService.upsertGrant(CurrentUser.id(), toolName,
                r.getAllowed(), r.getRequireConfirm(), r.getMaxAmount(), r.getDailyLimit()));
    }

    /** 我的 Agent 动作审计（分页；decision 可选 executed/blocked/queued/failed/rejected） */
    @GetMapping("/agent/actions")
    public ApiResponse<Page<AiAgentActionEntity>> agentActions(@RequestParam(defaultValue = "1") long page,
                                                               @RequestParam(defaultValue = "20") long size,
                                                               @RequestParam(required = false) String decision) {
        return ApiResponse.ok(agentService.actions(CurrentUser.id(), page, size, decision));
    }

    /** 人工确认待确认动作（queued → executed；R3 高风险动作只能走这里） */
    @PostMapping("/agent/actions/{id}/confirm")
    public ApiResponse<Map<String, Object>> confirmAgentAction(@PathVariable Long id) {
        return ApiResponse.ok(agentService.confirm(id));
    }

    /** 人工拒绝待确认动作（queued → rejected） */
    @PostMapping("/agent/actions/{id}/reject")
    public ApiResponse<Map<String, Object>> rejectAgentAction(@PathVariable Long id,
                                                              @RequestBody(required = false) Map<String, String> body) {
        agentService.reject(id, body == null ? null : body.get("reason"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("actionId", id);
        out.put("status", "rejected");
        return ApiResponse.ok(out);
    }
}
