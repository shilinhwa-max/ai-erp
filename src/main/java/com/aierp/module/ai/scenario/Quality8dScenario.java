package com.aierp.module.ai.scenario;

import org.springframework.stereotype.Component;

import java.util.List;

/**
 * quality_8d（V30）：质量问题 8D 报告草稿生成。
 * 纯文本生成，不挂工具（避免模型越权改数据），生成的草稿由人工确认后写入 8D 台账。
 */
@Component
public class Quality8dScenario implements AiScenario {

    @Override
    public String code() {
        return "quality_8d";
    }

    @Override
    public String name() {
        return "质量 8D";
    }

    @Override
    public String systemHint() {
        return """
                你是制造业质量工程师，负责输出 8D 报告草稿。用户会给出问题现象、数量、批次、客诉等信息。
                严格按以下结构输出，每一步给出可执行内容，不要空泛：
                D1 小组成员：建议角色（质量/工艺/生产/供应商质量）与职责
                D2 问题描述：5W2H（何时、何地、何物、何事、何人、如何、多少），量化影响
                D3 临时遏制措施：隔离、全检、加严检验，含责任人建议
                D4 根本原因：从人、机、料、法、环、测六个维度推演，区分「已确认原因」与「待验证假设」
                D5 永久纠正措施：针对根因的对策，含验证方法
                D6 措施验证：验证数据与判定标准
                D7 预防再发：更新 SOP/检验标准/防错装置
                D8 团队总结：经验沉淀与横向展开
                要求：不臆造具体数据，缺失信息写「待补充」；结论与推断分开标注。
                """;
    }

    @Override
    public List<String> allowedTools() {
        return List.of();
    }
}
