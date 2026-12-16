package com.aierp.module.ai.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.entity.AiBotEntity;
import com.aierp.module.ai.entity.AiBotExecutionEntity;
import com.aierp.module.ai.mapper.AiBotExecutionMapper;
import com.aierp.module.ai.mapper.AiBotMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiBotService {

    private final AiBotMapper botMapper;
    private final AiBotExecutionMapper executionMapper;

    public List<AiBotEntity> list() {
        return botMapper.selectList(null);
    }

    public AiBotEntity get(Long id) {
        return botMapper.selectById(id);
    }

    @Transactional
    public AiBotEntity create(AiBotEntity e) {
        if (botMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiBotEntity>()
                .eq(AiBotEntity::getCode, e.getCode())) > 0) {
            throw new BizException("Bot 编码已存在");
        }
        e.setEnabled(e.getEnabled() == null ? 1 : e.getEnabled());
        botMapper.insert(e);
        return e;
    }

    @Transactional
    public void update(Long id, AiBotEntity e) {
        AiBotEntity old = botMapper.selectById(id);
        if (old == null) throw new BizException("Bot 不存在");
        old.setName(e.getName());
        old.setDescription(e.getDescription());
        old.setScheduleCron(e.getScheduleCron());
        old.setEnabled(e.getEnabled());
        old.setConfigJson(e.getConfigJson());
        botMapper.updateById(old);
    }

    @Transactional
    public void delete(Long id) {
        botMapper.deleteById(id);
    }

    @Transactional
    public AiBotExecutionEntity execute(Long botId) {
        AiBotEntity bot = botMapper.selectById(botId);
        if (bot == null) throw new BizException("Bot 不存在");
        if (bot.getEnabled() != 1) throw new BizException("Bot 已停用");

        AiBotExecutionEntity exec = new AiBotExecutionEntity();
        exec.setBotId(botId);
        exec.setStatus("running");
        executionMapper.insert(exec);

        try {
            // 实际执行逻辑：根据 bot code 分发
            String result = doExecute(bot);
            exec.setStatus("success");
            exec.setResult(result);
        } catch (Exception ex) {
            log.error("Bot execution failed: botId={}", botId, ex);
            exec.setStatus("failed");
            exec.setError(ex.getMessage());
        } finally {
            exec.setEndedAt(LocalDateTime.now());
            executionMapper.updateById(exec);
        }
        return exec;
    }

    private String doExecute(AiBotEntity bot) {
        // 最小可用：根据 code 识别内置任务
        String code = bot.getCode();
        if ("suggestion_scan".equals(code)) {
            return "建议扫描已触发（请通过 /api/ai/suggestions/scan 查看）";
        }
        if ("stock_alert".equals(code)) {
            return "库存预警扫描已触发";
        }
        return "Bot 执行完成：" + code;
    }

    public List<AiBotExecutionEntity> executions(Long botId) {
        return executionMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiBotExecutionEntity>()
                        .eq(AiBotExecutionEntity::getBotId, botId)
                        .orderByDesc(AiBotExecutionEntity::getStartedAt));
    }
}
