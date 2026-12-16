package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.ai.dsl.DslExecutor;
import com.aierp.module.ai.dto.AiChatReq;
import com.aierp.module.ai.dto.AiChatResp;
import com.aierp.module.ai.entity.AiConversationEntity;
import com.aierp.module.ai.entity.AiMessageEntity;
import com.aierp.module.ai.gateway.ChatMessage;
import com.aierp.module.ai.gateway.ChatResult;
import com.aierp.module.ai.gateway.ModelGateway;
import com.aierp.module.ai.gateway.ToolDef;
import com.aierp.module.ai.scenario.AiScenario;
import com.aierp.module.ai.scenario.ScenarioRegistry;
import com.aierp.module.ai.tool.ToolContext;
import com.aierp.module.ai.tool.ToolRegistry;
import com.aierp.module.ai.tool.ToolResult;
import com.aierp.module.ai.tool.ToolSpec;
import com.aierp.module.system.entity.SysRole;
import com.aierp.module.system.entity.SysUser;
import com.aierp.module.system.mapper.SysRoleMapper;
import com.aierp.module.system.mapper.SysUserMapper;
import com.aierp.module.system.mapper.SysUserRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * AI 会话编排：模型调用 → 工具循环（限场景白名单）→ 证据链 → 留痕。
 * 安全边界：工具结果一律作为 tool 消息回传；L1 产物固定 draft。
 */
@Service
public class AiChatService {

    private static final Logger log = LoggerFactory.getLogger(AiChatService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_TOOL_ROUNDS = 4;

    private final ModelGateway modelGateway;
    private final ScenarioRegistry scenarioRegistry;
    private final ToolRegistry toolRegistry;
    private final com.aierp.module.ai.mapper.AiConversationMapper conversationMapper;
    private final com.aierp.module.ai.mapper.AiMessageMapper messageMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final com.aierp.common.ratelimit.RateLimiterService rateLimiter;
    private final AiAgentService agentService;

    public AiChatService(ModelGateway modelGateway, ScenarioRegistry scenarioRegistry, ToolRegistry toolRegistry,
                         com.aierp.module.ai.mapper.AiConversationMapper conversationMapper,
                         com.aierp.module.ai.mapper.AiMessageMapper messageMapper,
                         SysUserMapper userMapper, SysUserRoleMapper userRoleMapper, SysRoleMapper roleMapper,
                         com.aierp.common.ratelimit.RateLimiterService rateLimiter,
                         AiAgentService agentService) {
        this.modelGateway = modelGateway;
        this.scenarioRegistry = scenarioRegistry;
        this.toolRegistry = toolRegistry;
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.userMapper = userMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.rateLimiter = rateLimiter;
        this.agentService = agentService;
    }

    /**
     * 注意：刻意不加方法级 @Transactional（C01）——LLM 网关调用与工具循环耗时数秒至数十秒，
     * 若开事务会长时间占用连接池；失败留痕 saveMessage("failed") 也依赖自提交，
     * 否则会随整体回滚丢失。会话与消息为独立自提交写，不要求原子性。
     */
    public AiChatResp chat(AiChatReq req) {
        Long userId = CurrentUser.id();
        if (userId == null) {
            throw new BizException(401, "未登录");
        }
        // D03：AI 调用限流——每用户 20 次/分钟，超限 429
        if (!rateLimiter.tryAcquire("ai:chat:" + userId, 20, java.time.Duration.ofMinutes(1))) {
            throw new BizException(429, "AI 调用过于频繁（20 次/分钟），请稍后再试");
        }
        AiScenario scenario = scenarioRegistry.get(req.getScenario());
        DslExecutor.DataScope scope = resolveDataScope(userId);

        AiConversationEntity conv;
        if (req.getConversationId() != null) {
            conv = conversationMapper.selectById(req.getConversationId());
            if (conv == null || !userId.equals(conv.getUserId())) {
                throw new BizException(404, "会话不存在");
            }
        } else {
            conv = new AiConversationEntity();
            conv.setUserId(userId);
            conv.setScenarioCode(scenario.code());
            conv.setTitle(req.getMessage().length() > 50 ? req.getMessage().substring(0, 50) : req.getMessage());
            conv.setStartedAt(LocalDateTime.now());
            conversationMapper.insert(conv);
        }

        saveMessage(conv.getId(), "user", req.getMessage(), null, null, 0, 0, null, "success", null, 0L);

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.builder().role("system").content(buildSystemPrompt(scenario)).build());
        for (AiMessageEntity m : recentMessages(conv.getId())) {
            if ("assistant".equals(m.getRole()) && m.getContent() != null) {
                messages.add(ChatMessage.builder().role("assistant").content(m.getContent()).build());
            }
        }
        messages.add(ChatMessage.builder().role("user").content(req.getMessage()).build());

        List<ToolDef> toolDefs = toolDefs(scenario);
        ToolContext ctx = new ToolContext(userId, CurrentUser.username(), scope, conv.getId());

        ChatResult finalResult = null;
        String lastEvidence = null;
        int totalIn = 0;
        int totalOut = 0;
        long startedAt = System.currentTimeMillis();
        try {
            for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
                ChatResult result = modelGateway.chat(messages, toolDefs);
                totalIn += result.getTokensIn();
                totalOut += result.getTokensOut();
                if (result.getToolCalls() == null || result.getToolCalls().isBlank()) {
                    finalResult = result;
                    break;
                }
                saveMessage(conv.getId(), "assistant", result.getContent(), result.getToolCalls(), null,
                        result.getTokensIn(), result.getTokensOut(), result.getModel(), "success", null,
                        System.currentTimeMillis() - startedAt);
                messages.add(ChatMessage.builder().role("assistant")
                        .content(result.getContent()).toolCalls(result.getToolCalls()).build());

                JsonNode calls = MAPPER.readTree(result.getToolCalls());
                for (JsonNode call : calls) {
                    String id = call.path("id").asText();
                    String name = call.path("function").path("name").asText();
                    String args = call.path("function").path("arguments").asText("{}");
                    messages.add(ChatMessage.builder().role("tool").toolCallId(id).content(runTool(name, args, ctx)).build());
                }
            }
            if (finalResult == null) {
                throw new BizException(502, "AI 工具调用轮次超限");
            }

            String answer = finalResult.getContent() == null ? "" : finalResult.getContent();
            lastEvidence = extractEvidenceJson(answer);
            saveMessage(conv.getId(), "assistant", answer, null, lastEvidence,
                    finalResult.getTokensIn(), finalResult.getTokensOut(), finalResult.getModel(), "success", null,
                    System.currentTimeMillis() - startedAt);

            AiChatResp resp = new AiChatResp();
            resp.setConversationId(conv.getId());
            resp.setAnswer(answer);
            resp.setEvidence(lastEvidence);
            resp.setCalc(extractCalc(lastEvidence));
            resp.setConfidence(extractConfidence(lastEvidence));
            resp.setTokensIn(totalIn);
            resp.setTokensOut(totalOut);
            return resp;
        } catch (BizException e) {
            saveMessage(conv.getId(), "assistant", null, null, null, totalIn, totalOut, null, "failed", e.getMessage(),
                    System.currentTimeMillis() - startedAt);
            throw e;
        } catch (Exception e) {
            // R-13：不向客户端拼接模型/内部异常原文，凭 traceId 关联日志定位
            String traceId = org.slf4j.MDC.get(com.aierp.common.logging.TraceIdFilter.MDC_KEY);
            log.error("AI 会话失败 conv={} traceId={}", conv.getId(), traceId, e);
            saveMessage(conv.getId(), "assistant", null, null, null, totalIn, totalOut, null, "failed", e.getMessage(),
                    System.currentTimeMillis() - startedAt);
            throw new BizException(502, "AI 服务暂时不可用，请凭 traceId=" + traceId + " 联系管理员");
        }
    }

    /**
     * Agent 工具执行闸门（V17 阶段 C）：
     * 授权决策（禁用/日限额/金额上限）→ 需确认动作进人工确认队列 → 否则执行；
     * 每次调用（executed/blocked/queued/failed）都落 ai_agent_action 审计。
     */
    private String runTool(String name, String args, ToolContext ctx) {
        ToolSpec spec = toolRegistry.spec(name);
        if (spec == null) {
            return "{\"error\":\"未知工具 " + name + "\"}";
        }
        long t0 = System.currentTimeMillis();
        try {
            AiAgentService.Decision d = agentService.decide(ctx.userId(), spec, args);
            if (!d.allowed()) {
                agentService.recordBlocked(ctx, spec, args, d.reason());
                return "{\"error\":\"403 授权拦截: " + d.reason() + "，已拒绝执行\"}";
            }
            if (d.needsConfirm()) {
                Long actionId = agentService.enqueue(ctx, spec, args, d.reason());
                ObjectNode n = MAPPER.createObjectNode();
                n.put("status", "pending_confirmation");
                n.put("actionId", actionId);
                n.put("message", "该动作需人工确认（" + d.reason() + "），已进入 Agent 确认队列，AI 不可自动执行；"
                        + "请在回答中提醒用户到「AI 助手 · Agent 控制台」确认。");
                return n.toString();
            }
            ToolResult r = toolRegistry.execute(name, args, ctx);
            agentService.recordExecuted(ctx, spec, args, r.dataJson(), System.currentTimeMillis() - t0);
            ObjectNode n = MAPPER.createObjectNode();
            n.put("data", r.dataJson());
            n.put("evidence", r.evidenceJson());
            return n.toString();
        } catch (BizException e) {
            long cost = System.currentTimeMillis() - t0;
            if (e.getCode() == 403) {
                agentService.recordBlocked(ctx, spec, args, e.getMessage());
            } else {
                agentService.recordFailed(ctx, spec, args, e.getCode() + " " + e.getMessage(), cost);
            }
            return "{\"error\":\"" + e.getCode() + " " + e.getMessage() + "\"}";
        } catch (Exception e) {
            agentService.recordFailed(ctx, spec, args, "工具执行失败: " + e.getMessage(),
                    System.currentTimeMillis() - t0);
            return "{\"error\":\"工具执行失败: " + e.getMessage() + "\"}";
        }
    }

    private List<ToolDef> toolDefs(AiScenario scenario) {
        List<ToolDef> defs = new ArrayList<>();
        for (String name : scenario.allowedTools()) {
            ToolSpec spec = toolRegistry.spec(name);
            if (spec != null) {
                defs.add(new ToolDef(spec.getName(), spec.getDescription(), spec.getParametersJsonSchema()));
            }
        }
        return defs;
    }

    private String buildSystemPrompt(AiScenario scenario) {
        return "你是 AI-ERP 的业务助手，当前场景：" + scenario.name() + "（" + scenario.code() + "）。\n"
                + scenario.systemHint() + "\n"
                + "硬性规则：\n"
                + "1. 不要编造数据；所有数字必须来自工具返回。\n"
                + "2. 涉及写操作只允许调用场景内注册工具，且产物为草稿，必须提醒用户人工确认。\n"
                + "3. 回答末尾必须附上证据 JSON（如 {\"evidence\":{\"sources\":[...],\"calc\":\"...\",\"confidence\":\"high|medium|low\"}}）。\n"
                + "4. 用户问题含糊（如缺日期范围）时，先询问澄清，不要猜测。";
    }

    private List<AiMessageEntity> recentMessages(Long conversationId) {
        List<AiMessageEntity> list = messageMapper.selectList(new LambdaQueryWrapper<AiMessageEntity>()
                .eq(AiMessageEntity::getConversationId, conversationId)
                .eq(AiMessageEntity::getStatus, "success")
                .orderByDesc(AiMessageEntity::getId).last("LIMIT 20"));
        java.util.Collections.reverse(list);
        return list;
    }

    private void saveMessage(Long convId, String role, String content, String toolCalls, String evidence,
                             int tokensIn, int tokensOut, String model, String status, String error, Long latencyMs) {
        AiMessageEntity m = new AiMessageEntity();
        m.setConversationId(convId);
        m.setRole(role);
        m.setContent(content);
        m.setToolCalls(toolCalls);
        m.setEvidence(evidence);
        m.setTokensIn(tokensIn);
        m.setTokensOut(tokensOut);
        m.setModel(model);
        m.setStatus(status);
        m.setErrorDetail(error);
        m.setLatencyMs(latencyMs);
        m.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(m);
    }

    private DslExecutor.DataScope resolveDataScope(Long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            return new DslExecutor.DataScope(3, userId, null);
        }
        List<Long> roleIds = userRoleMapper.selectList(new LambdaQueryWrapper<com.aierp.module.system.entity.SysUserRole>()
                        .eq(com.aierp.module.system.entity.SysUserRole::getUserId, userId))
                .stream().map(com.aierp.module.system.entity.SysUserRole::getRoleId).toList();
        if (roleIds.isEmpty()) {
            return new DslExecutor.DataScope(3, userId, user.getDeptId());
        }
        int scope = roleMapper.selectBatchIds(roleIds).stream()
                .map(SysRole::getDataScope).filter(s -> s != null)
                .min(Integer::compareTo).orElse(3);
        return new DslExecutor.DataScope(scope, userId, user.getDeptId());
    }

    private String extractEvidenceJson(String answer) {
        if (answer == null) return null;
        int idx = answer.lastIndexOf("\"evidence\"");
        if (idx < 0) return null;
        int start = answer.lastIndexOf('{', idx);
        int end = answer.lastIndexOf('}');
        if (start < 0 || end <= start) return null;
        return answer.substring(start, end + 1);
    }

    private String extractConfidence(String evidenceJson) {
        if (evidenceJson == null) return null;
        try {
            JsonNode n = MAPPER.readTree(evidenceJson);
            String c = n.path("evidence").path("confidence").asText(null);
            return c != null ? c : n.path("confidence").asText(null);
        } catch (Exception e) {
            return null;
        }
    }

    /** C08：从证据 JSON 提取计算口径 calc（与 confidence 同级或嵌于 evidence 下，两种结构都兼容）。 */
    private String extractCalc(String evidenceJson) {
        if (evidenceJson == null) return null;
        try {
            JsonNode n = MAPPER.readTree(evidenceJson);
            String c = n.path("evidence").path("calc").asText(null);
            return c != null ? c : n.path("calc").asText(null);
        } catch (Exception e) {
            return null;
        }
    }
}
