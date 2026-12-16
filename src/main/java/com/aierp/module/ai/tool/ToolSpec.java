package com.aierp.module.ai.tool;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

/**
 * 工具定义（流程文件 §5 步骤 3.1/3.2 统一声明）：
 * 名称/版本、描述、风险等级 R0–R4、输入/输出 JSON Schema、
 * 业务权限要求、只读/草稿/写入、幂等、人工确认、超时、失败行为、数据域。
 *
 * 风险分级（§5 步骤 3.2，产品属性而非模型判断）：
 * - R0 读取类、无副作用查询：默认仅校验与数据范围
 * - R1 分析建议类：默认返回证据和可观测
 * - R2 创建业务单据/发起过账等可回滚写入：默认只生成草稿，记录幂等键
 * - R3 审批/过账/核销/主数据修改：明确授权，需要人工确认
 * - R4 高危操作（越权/大范围组织变更等）：双确认、上限、强审计，禁止 AI 自动执行
 *
 * 校验在 {@link ToolRegistry} 注册时强制（不合法即启动失败）。
 */
@Getter
@Setter
public class ToolSpec {

    public static final int R0 = 0;
    public static final int R1 = 1;
    public static final int R2 = 2;
    public static final int R3 = 3;
    public static final int R4 = 4;

    /** 写入模式：仅读取 */
    public static final String WRITE_READ_ONLY = "read_only";
    /** 写入模式：只生成草稿，人工确认后才推进 */
    public static final String WRITE_DRAFT = "draft";
    /** 写入模式：直接写入（需幂等 + 人工确认级别） */
    public static final String WRITE_DIRECT = "write";

    private String name;
    private String description;
    private int riskLevel;
    private String version = "1.0";
    private String parametersJsonSchema;
    private String outputJsonSchema;
    /** 除入口级 ai:use 外，调用该工具还需具备的业务权限（PermissionService 匹配规则） */
    private List<String> requiredPermissions = List.of();
    private String writeMode = WRITE_READ_ONLY;
    private boolean idempotencySupported;
    private boolean requiresHumanApproval;
    private long timeoutMs = 10_000L;
    /** 失败行为：fail_fast（默认）| degrade_read（降级为只读说明） */
    private String failureMode = "fail_fast";
    private List<String> dataDomains;

    public ToolSpec() {
    }

    public ToolSpec(String name, String description, int riskLevel, String parametersJsonSchema) {
        this.name = name;
        this.description = description;
        this.riskLevel = riskLevel;
        this.parametersJsonSchema = parametersJsonSchema;
    }

    /** 只读工具工厂（R0/R1） */
    public static ToolSpec readOnly(String name, String description, int riskLevel,
                                    String parametersJsonSchema, String outputJsonSchema,
                                    List<String> requiredPermissions) {
        ToolSpec s = new ToolSpec(name, description, riskLevel, parametersJsonSchema);
        s.setOutputJsonSchema(outputJsonSchema);
        s.setRequiredPermissions(requiredPermissions);
        s.setWriteMode(WRITE_READ_ONLY);
        s.setIdempotencySupported(true);
        return s;
    }

    /** 草稿写入工具工厂（R2：草稿 + 幂等） */
    public static ToolSpec draft(String name, String description,
                                 String parametersJsonSchema, String outputJsonSchema,
                                 List<String> requiredPermissions) {
        ToolSpec s = new ToolSpec(name, description, R2, parametersJsonSchema);
        s.setOutputJsonSchema(outputJsonSchema);
        s.setRequiredPermissions(requiredPermissions);
        s.setWriteMode(WRITE_DRAFT);
        s.setIdempotencySupported(true);
        s.setRequiresHumanApproval(false);
        return s;
    }

    /** 审批写入工具工厂（R3：直接写入但强制人工确认，AI 只可发起、不可自动执行） */
    public static ToolSpec writeWithApproval(String name, String description,
                                             String parametersJsonSchema, String outputJsonSchema,
                                             List<String> requiredPermissions) {
        ToolSpec s = new ToolSpec(name, description, R3, parametersJsonSchema);
        s.setOutputJsonSchema(outputJsonSchema);
        s.setRequiredPermissions(requiredPermissions);
        s.setWriteMode(WRITE_DIRECT);
        s.setIdempotencySupported(true);
        s.setRequiresHumanApproval(true);
        return s;
    }
}
