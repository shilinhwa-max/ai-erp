package com.aierp.module.ai.intent;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * 结构化意图（P4b 收尾）：把自然语言提问解析为「意图 + 实体 + 缺失项 + 建议工具」。
 *
 * <p>确定性规则解析（不依赖 LLM），用于：</p>
 * <ul>
 *   <li>控制台 AI 面板实时预览用户问题对应的动作与参数（确认后再执行）；</li>
 *   <li>对话链路前置的意图路由（FEATURE_TRACEABILITY 原「结构化意图 ❌」项）。</li>
 * </ul>
 */
@Data
public class StructuredIntent {

    /** 意图编码，见 {@link IntentParser} 规则表 */
    private String intent;

    /** 意图中文名 */
    private String label;

    /** high / medium / low */
    private String confidence;

    /** 抽取到的实体（material/qty/amount/date/customer/warehouse/orderNo…） */
    private LinkedHashMap<String, String> entities = new LinkedHashMap<>();

    /** 缺失的必填实体（执行前需补齐） */
    private List<String> missing = new ArrayList<>();

    /** 建议调用的工具名（无则 null） */
    private String suggestedTool;

    /** 给人看的执行说明 */
    private String suggestedAction;

    /** 原始输入 */
    private String raw;

    public void addEntity(String key, String value) {
        if (value != null && !value.isBlank()) {
            entities.put(key, value);
        }
    }

    public void addMissing(String key) {
        if (!missing.contains(key)) {
            missing.add(key);
        }
    }
}
