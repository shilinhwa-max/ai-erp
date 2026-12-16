package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.ai.dsl.DslExecutor;
import com.aierp.module.ai.entity.AiAgentActionEntity;
import com.aierp.module.ai.entity.AiAgentGrantEntity;
import com.aierp.module.ai.mapper.AiAgentActionMapper;
import com.aierp.module.ai.mapper.AiAgentGrantMapper;
import com.aierp.module.ai.tool.ToolContext;
import com.aierp.module.ai.tool.ToolRegistry;
import com.aierp.module.ai.tool.ToolResult;
import com.aierp.module.ai.tool.ToolSpec;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 真实 AI Agent 授权与动作审计（V17，P3 阶段 C）：
 * - decide：调用前决策（禁用 / 日限额 / 金额上限 / 二次确认；R3+ 强制人工确认，授权不可放开）
 * - enqueue/confirm/reject：需确认动作进入人工确认队列（queued → executed/rejected/failed）
 * - 全量动作留痕（executed/blocked/queued/failed/rejected）
 * RBAC（ToolRegistry.requiredPermissions）始终是能力上限，本服务只会收紧，不会放大权限。
 */
@Service
public class AiAgentService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int SUMMARY_MAX = 2000;
    private static final List<String> AMOUNT_KEYS = List.of("amount", "totalAmount");

    private final AiAgentGrantMapper grantMapper;
    private final AiAgentActionMapper actionMapper;
    private final ToolRegistry toolRegistry;

    public AiAgentService(AiAgentGrantMapper grantMapper, AiAgentActionMapper actionMapper,
                          ToolRegistry toolRegistry) {
        this.grantMapper = grantMapper;
        this.actionMapper = actionMapper;
        this.toolRegistry = toolRegistry;
    }

    /** 决策结果：allowed=是否放行；needsConfirm=是否需人工确认后执行 */
    public record Decision(boolean allowed, boolean needsConfirm, String reason) {
    }

    /** 调用前决策（不写库；审计由 record/enqueue 落） */
    public Decision decide(Long userId, ToolSpec spec, String argsJson) {
        if (spec.getRiskLevel() >= ToolSpec.R3 || spec.isRequiresHumanApproval()) {
            return new Decision(true, true,
                    "R" + spec.getRiskLevel() + " 高风险动作：强制人工确认（授权不可放开）");
        }
        AiAgentGrantEntity grant = selectGrant(userId, spec.getName());
        if (grant == null) {
            return new Decision(true, false, null);
        }
        if (grant.getIsAllowed() == null || grant.getIsAllowed() != 1) {
            return new Decision(false, false, "工具已被授权禁用");
        }
        if (grant.getDailyLimit() != null && countToday(userId, spec.getName()) >= grant.getDailyLimit()) {
            return new Decision(false, false, "已达每日调用上限 " + grant.getDailyLimit() + " 次");
        }
        BigDecimal amount = extractAmount(argsJson);
        if (grant.getMaxAmount() != null && amount != null && amount.compareTo(grant.getMaxAmount()) > 0) {
            return new Decision(false, false, "金额 " + plain(amount) + " 超过授权上限 " + plain(grant.getMaxAmount()));
        }
        if (grant.getRequireConfirm() != null && grant.getRequireConfirm() == 1) {
            return new Decision(true, true, "授权要求二次确认");
        }
        return new Decision(true, false, null);
    }

    public Long enqueue(ToolContext ctx, ToolSpec spec, String argsJson, String reason) {
        return insert(ctx.userId(), ctx.conversationId(), spec, argsJson, "queued", reason, null, null);
    }

    public void recordBlocked(ToolContext ctx, ToolSpec spec, String argsJson, String reason) {
        insert(ctx.userId(), ctx.conversationId(), spec, argsJson, "blocked", reason, null, null);
    }

    public void recordExecuted(ToolContext ctx, ToolSpec spec, String argsJson, String resultJson, long latencyMs) {
        insert(ctx.userId(), ctx.conversationId(), spec, argsJson, "executed", null, resultJson, latencyMs);
    }

    public void recordFailed(ToolContext ctx, ToolSpec spec, String argsJson, String error, long latencyMs) {
        insert(ctx.userId(), ctx.conversationId(), spec, argsJson, "failed", error, null, latencyMs);
    }

    /** 人工确认后执行（queued → executed/failed）；RBAC 按确认人当前身份校验 */
    @Transactional
    public Map<String, Object> confirm(Long actionId) {
        AiAgentActionEntity action = actionMapper.selectById(actionId);
        if (action == null) {
            throw new BizException(404, "动作不存在: " + actionId);
        }
        if (!"queued".equals(action.getDecision())) {
            throw new BizException(409, "仅待确认(queued)动作可确认，当前: " + action.getDecision());
        }
        if (toolRegistry.spec(action.getToolName()) == null) {
            throw new BizException(409, "工具已下线: " + action.getToolName());
        }
        Long operator = CurrentUser.id();
        long t0 = System.currentTimeMillis();
        ToolContext ctx = new ToolContext(operator, CurrentUser.username(),
                new DslExecutor.DataScope(3, operator, null), action.getConversationId());
        try {
            ToolResult r = toolRegistry.execute(action.getToolName(), action.getArgsJson(), ctx);
            action.setDecision("executed");
            action.setResultSummary(truncate(r.dataJson()));
            action.setLatencyMs(System.currentTimeMillis() - t0);
            finish(action, operator);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("actionId", actionId);
            out.put("toolName", action.getToolName());
            out.put("status", "executed");
            out.put("result", parseOrRaw(r.dataJson()));
            return out;
        } catch (BizException e) {
            action.setDecision("failed");
            action.setReason(truncate255(e.getCode() + " " + e.getMessage()));
            action.setLatencyMs(System.currentTimeMillis() - t0);
            finish(action, operator);
            throw e;
        }
    }

    @Transactional
    public void reject(Long actionId, String reason) {
        AiAgentActionEntity action = actionMapper.selectById(actionId);
        if (action == null) {
            throw new BizException(404, "动作不存在: " + actionId);
        }
        if (!"queued".equals(action.getDecision())) {
            throw new BizException(409, "仅待确认(queued)动作可拒绝，当前: " + action.getDecision());
        }
        action.setDecision("rejected");
        action.setReason(reason == null || reason.isBlank() ? "人工拒绝" : truncate255(reason));
        finish(action, CurrentUser.id());
    }

    /** 工具授权目录：全部注册工具 + 当前用户授权 + 今日用量 */
    public List<Map<String, Object>> catalog(Long userId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String name : toolRegistry.names()) {
            ToolSpec spec = toolRegistry.spec(name);
            AiAgentGrantEntity grant = selectGrant(userId, name);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", spec.getName());
            m.put("description", spec.getDescription());
            m.put("riskLevel", spec.getRiskLevel());
            m.put("riskLabel", "R" + spec.getRiskLevel());
            m.put("writeMode", spec.getWriteMode());
            m.put("requiresHumanApproval", spec.isRequiresHumanApproval());
            m.put("forcedConfirm", spec.getRiskLevel() >= ToolSpec.R3 || spec.isRequiresHumanApproval());
            m.put("allowed", grant == null || grant.getIsAllowed() == null || grant.getIsAllowed() == 1);
            m.put("requireConfirm", grant != null && grant.getRequireConfirm() != null && grant.getRequireConfirm() == 1);
            m.put("maxAmount", grant == null ? null : grant.getMaxAmount());
            m.put("dailyLimit", grant == null ? null : grant.getDailyLimit());
            m.put("todayUsed", countToday(userId, name));
            m.put("customized", grant != null);
            out.add(m);
        }
        return out;
    }

    /** 更新（或新建）授权：allowed/requireConfirm/maxAmount/dailyLimit，null 上限=清除 */
    public Map<String, Object> upsertGrant(Long userId, String toolName, Boolean allowed, Boolean requireConfirm,
                                           BigDecimal maxAmount, Integer dailyLimit) {
        if (toolRegistry.spec(toolName) == null) {
            throw new BizException(400, "未知工具: " + toolName);
        }
        if (maxAmount != null && maxAmount.signum() < 0) {
            throw new BizException(400, "金额上限不能为负");
        }
        if (dailyLimit != null && dailyLimit < 0) {
            throw new BizException(400, "每日调用上限不能为负");
        }
        LocalDateTime now = LocalDateTime.now();
        AiAgentGrantEntity grant = selectGrant(userId, toolName);
        if (grant == null) {
            grant = new AiAgentGrantEntity();
            grant.setUserId(userId);
            grant.setToolName(toolName);
            grant.setIsAllowed(allowed == null || allowed ? 1 : 0);
            grant.setRequireConfirm(requireConfirm != null && requireConfirm ? 1 : 0);
            grant.setMaxAmount(maxAmount);
            grant.setDailyLimit(dailyLimit);
            grant.setCreatedAt(now);
            grant.setUpdatedAt(now);
            grantMapper.insert(grant);
        } else {
            // updateById 忽略 null（无法清空上限），显式 set null
            grantMapper.update(null, new LambdaUpdateWrapper<AiAgentGrantEntity>()
                    .eq(AiAgentGrantEntity::getId, grant.getId())
                    .set(AiAgentGrantEntity::getIsAllowed, allowed == null || allowed ? 1 : 0)
                    .set(AiAgentGrantEntity::getRequireConfirm, requireConfirm != null && requireConfirm ? 1 : 0)
                    .set(AiAgentGrantEntity::getMaxAmount, maxAmount)
                    .set(AiAgentGrantEntity::getDailyLimit, dailyLimit)
                    .set(AiAgentGrantEntity::getUpdatedAt, now));
        }
        for (Map<String, Object> entry : catalog(userId)) {
            if (toolName.equals(entry.get("name"))) {
                return entry;
            }
        }
        throw new BizException(500, "授权已保存但目录读取失败: " + toolName);
    }

    /** 我的动作审计（分页，倒序） */
    public Page<AiAgentActionEntity> actions(Long userId, long page, long size, String decision) {
        return actionMapper.selectPage(new Page<>(page, size), new LambdaQueryWrapper<AiAgentActionEntity>()
                .eq(AiAgentActionEntity::getUserId, userId)
                .eq(decision != null && !decision.isBlank(), AiAgentActionEntity::getDecision, decision)
                .orderByDesc(AiAgentActionEntity::getId));
    }

    private AiAgentGrantEntity selectGrant(Long userId, String toolName) {
        return grantMapper.selectOne(new LambdaQueryWrapper<AiAgentGrantEntity>()
                .eq(AiAgentGrantEntity::getUserId, userId)
                .eq(AiAgentGrantEntity::getToolName, toolName));
    }

    /** 今日已发生（executed+queued）调用数，用于日限额 */
    public long countToday(Long userId, String toolName) {
        Long n = actionMapper.selectCount(new LambdaQueryWrapper<AiAgentActionEntity>()
                .eq(AiAgentActionEntity::getUserId, userId)
                .eq(AiAgentActionEntity::getToolName, toolName)
                .ge(AiAgentActionEntity::getCreatedAt, LocalDate.now().atStartOfDay())
                .in(AiAgentActionEntity::getDecision, List.of("executed", "queued")));
        return n == null ? 0 : n;
    }

    /** 金额提取：优先 amount/totalAmount，其次 qty*price（价格缺失=无法判定，不拦截） */
    public static BigDecimal extractAmount(String argsJson) {
        try {
            JsonNode a = MAPPER.readTree(argsJson == null || argsJson.isBlank() ? "{}" : argsJson);
            for (String k : AMOUNT_KEYS) {
                if (a.path(k).isNumber()) {
                    return a.path(k).decimalValue();
                }
            }
            if (a.path("qty").isNumber() && a.path("price").isNumber()) {
                return a.path("qty").decimalValue().multiply(a.path("price").decimalValue());
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private Long insert(Long userId, Long conversationId, ToolSpec spec, String argsJson,
                        String decision, String reason, String result, Long latencyMs) {
        AiAgentActionEntity a = new AiAgentActionEntity();
        a.setUserId(userId);
        a.setConversationId(conversationId);
        a.setToolName(spec.getName());
        a.setRiskLevel(spec.getRiskLevel());
        a.setArgsJson(safeJson(argsJson));
        a.setDecision(decision);
        a.setReason(reason == null ? null : truncate255(reason));
        a.setResultSummary(truncate(result));
        a.setLatencyMs(latencyMs);
        a.setCreatedAt(LocalDateTime.now());
        actionMapper.insert(a);
        return a.getId();
    }

    private void finish(AiAgentActionEntity action, Long operator) {
        action.setDecidedBy(operator);
        action.setDecidedAt(LocalDateTime.now());
        actionMapper.updateById(action);
    }

    private static String safeJson(String s) {
        if (s == null || s.isBlank()) {
            return "{}";
        }
        try {
            MAPPER.readTree(s);
            return s;
        } catch (Exception e) {
            try {
                return "{\"_raw\":" + MAPPER.writeValueAsString(s) + "}";
            } catch (Exception ex) {
                return "{}";
            }
        }
    }

    private static String truncate(String s) {
        if (s == null || s.length() <= SUMMARY_MAX) {
            return s;
        }
        return s.substring(0, SUMMARY_MAX);
    }

    private static String truncate255(String s) {
        if (s == null || s.length() <= 255) {
            return s;
        }
        return s.substring(0, 255);
    }

    private static String plain(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString();
    }

    private Object parseOrRaw(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            return json;
        }
    }
}
