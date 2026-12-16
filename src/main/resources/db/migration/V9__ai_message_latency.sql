-- D02：模型调用观测指标——单次会话耗时（延迟）
ALTER TABLE ai_message ADD COLUMN latency_ms BIGINT NULL COMMENT '该条消息所属会话调用累计耗时(ms)';
