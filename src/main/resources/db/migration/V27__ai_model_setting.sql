-- V27 模型设置（运行时 LLM 网关配置：服务地址 / API Key / 模型 / 计费单价）
-- 设计：单行配置表（最多一条有效记录）；无记录时系统回落到 application.yml 的
-- aierp.deepseek.* 与 aierp.pricing.*（即 .env 注入值），保证零配置可启动。
-- API Key 仅在后端保存与使用，出参一律掩码；空值保存语义为"保持原值不变"。
CREATE TABLE ai_model_setting (
    id                BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键（单行配置）',
    base_url          VARCHAR(255)   NOT NULL COMMENT 'OpenAI 兼容服务地址，如 https://api.deepseek.com',
    api_key           VARCHAR(255)   NOT NULL DEFAULT '' COMMENT 'API Key（后端保存，出参掩码）',
    model             VARCHAR(128)   NOT NULL COMMENT '默认模型名',
    input_cny_per_1m  DECIMAL(10, 4) NOT NULL DEFAULT 2.0000 COMMENT '输入单价（元/百万 Token，费用估算用）',
    output_cny_per_1m DECIMAL(10, 4) NOT NULL DEFAULT 8.0000 COMMENT '输出单价（元/百万 Token，费用估算用）',
    create_time       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time       DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    create_by         BIGINT         NULL COMMENT '创建人',
    update_by         BIGINT         NULL COMMENT '更新人',
    is_deleted        TINYINT        NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1'
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '模型设置（单行配置）';
