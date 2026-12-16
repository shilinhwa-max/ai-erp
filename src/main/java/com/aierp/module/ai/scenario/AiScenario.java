package com.aierp.module.ai.scenario;

import java.util.List;

/**
 * 场景 = 行业问题模板 + 工具集 + 提示词要点。
 * 新增行业 = 新增一个实现并注册，不动内核（docs/05 §6）。
 */
public interface AiScenario {

    String code();

    String name();

    /** 场景专属系统提示要点（注入 ModelGateway 上下文） */
    String systemHint();

    /** 该场景允许的工具（白名单） */
    List<String> allowedTools();
}
