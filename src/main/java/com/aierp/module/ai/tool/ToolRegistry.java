package com.aierp.module.ai.tool;

import com.aierp.common.exception.BizException;
import com.aierp.common.security.PermissionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工具注册表（Action Fabric，工具清单 → 执行调度）。
 * 风险分级执行路径强制：
 * - R0/R1 只读：直接执行
 * - R2 草稿：只产 draft，人工确认后才进入业务提交
 * - R3/R4：一期不注册
 * 注册时校验 ToolSpec 合法性（Schema/风险/写入模式/幂等/超时），不合法即启动失败。
 */
@Component
public class ToolRegistry {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Map<String, ToolHandler> handlers = new LinkedHashMap<>();
    private final PermissionService permissionService;

    public ToolRegistry(List<ToolHandler> list, PermissionService permissionService) {
        this.permissionService = permissionService;
        for (ToolHandler h : list) {
            ToolSpec spec = h.spec();
            validate(spec);
            if (handlers.put(spec.getName(), h) != null) {
                throw new IllegalStateException("AI 工具重复注册: " + spec.getName());
            }
        }
    }

    /** C04：注册级 Spec 校验（流程文件 §5 步骤 3.1/3.2） */
    static void validate(ToolSpec spec) {
        if (spec == null) {
            throw new IllegalStateException("ToolSpec 不能为空");
        }
        String at = spec.getName() == null ? "<无名>" : spec.getName();
        if (spec.getName() == null || spec.getName().isBlank()) {
            throw new IllegalStateException("工具缺少 name");
        }
        if (spec.getDescription() == null || spec.getDescription().isBlank()) {
            throw new IllegalStateException("工具 " + at + " 缺少 description");
        }
        if (spec.getRiskLevel() < ToolSpec.R0 || spec.getRiskLevel() > ToolSpec.R4) {
            throw new IllegalStateException("工具 " + at + " 风险等级必须为 R0–R4，实际: " + spec.getRiskLevel());
        }
        requireJsonObject(spec.getParametersJsonSchema(), at + " 入参 Schema");
        if (spec.getOutputJsonSchema() != null && !spec.getOutputJsonSchema().isBlank()) {
            requireJsonObject(spec.getOutputJsonSchema(), at + " 出参 Schema");
        }
        if (spec.getRequiredPermissions() == null) {
            throw new IllegalStateException("工具 " + at + " requiredPermissions 不能为 null");
        }
        String wm = spec.getWriteMode();
        if (!ToolSpec.WRITE_READ_ONLY.equals(wm)
                && !ToolSpec.WRITE_DRAFT.equals(wm)
                && !ToolSpec.WRITE_DIRECT.equals(wm)) {
            throw new IllegalStateException("工具 " + at + " writeMode 非法: " + wm);
        }
        if (spec.getRiskLevel() <= ToolSpec.R1 && !ToolSpec.WRITE_READ_ONLY.equals(wm)) {
            throw new IllegalStateException("工具 " + at + " 为 R" + spec.getRiskLevel() + "（只读级），writeMode 必须是 read_only");
        }
        if (spec.getRiskLevel() >= ToolSpec.R2 && !spec.isIdempotencySupported()) {
            throw new IllegalStateException("工具 " + at + " 为 R" + spec.getRiskLevel() + "（写入级），必须支持幂等");
        }
        if (spec.getRiskLevel() >= ToolSpec.R3 && !spec.isRequiresHumanApproval()) {
            throw new IllegalStateException("工具 " + at + " 为 R" + spec.getRiskLevel() + "，必须要求人工确认");
        }
        if (spec.getTimeoutMs() <= 0) {
            throw new IllegalStateException("工具 " + at + " timeoutMs 必须为正数");
        }
    }

    private static void requireJsonObject(String schema, String label) {
        if (schema == null || schema.isBlank()) {
            throw new IllegalStateException(label + " 不能为空");
        }
        try {
            JsonNode n = MAPPER.readTree(schema);
            if (!n.isObject()) {
                throw new IllegalStateException(label + " 必须是 JSON 对象");
            }
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(label + " 不是合法 JSON: " + e.getMessage());
        }
    }

    public Set<String> names() {
        return handlers.keySet();
    }

    public ToolSpec spec(String name) {
        ToolHandler h = handlers.get(name);
        return h == null ? null : h.spec();
    }

    public ToolResult execute(String name, String argsJson, ToolContext context) {
        ToolHandler h = handlers.get(name);
        if (h == null) {
            throw new BizException(400, "未知工具: " + name + "，可用: " + handlers.keySet());
        }
        ToolSpec spec = h.spec();
        // 工具级业务权限（C03 统一授权的延伸；入口 ai:use 由 Controller 已校验）
        for (String perm : spec.getRequiredPermissions()) {
            if (!permissionService.check(perm)) {
                throw new BizException(403, "缺少工具权限: " + perm);
            }
        }
        JsonNode args;
        try {
            args = argsJson == null || argsJson.isBlank() ? MAPPER.createObjectNode() : MAPPER.readTree(argsJson);
        } catch (Exception e) {
            throw new BizException(400, "工具入参不是合法 JSON: " + e.getMessage());
        }
        return h.execute(args, context);
    }
}
