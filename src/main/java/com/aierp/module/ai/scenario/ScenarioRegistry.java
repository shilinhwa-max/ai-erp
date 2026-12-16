package com.aierp.module.ai.scenario;

import com.aierp.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 场景注册表：编码 → 场景。新增行业=新增 AiScenario 实现，不动内核。
 */
@Component
public class ScenarioRegistry {

    private final Map<String, AiScenario> scenarios = new LinkedHashMap<>();

    public ScenarioRegistry(List<AiScenario> list) {
        for (AiScenario s : list) {
            scenarios.put(s.code(), s);
        }
    }

    public AiScenario get(String code) {
        AiScenario s = scenarios.get(code);
        if (s == null) {
            throw new BizException(400, "未知场景: " + code + "，可用: " + scenarios.keySet());
        }
        return s;
    }

    public List<AiScenario> all() {
        return List.copyOf(scenarios.values());
    }
}
