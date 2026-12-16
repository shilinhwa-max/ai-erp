package com.aierp.module.ai.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * 模型设置（V27）：单行配置——服务地址 / API Key / 默认模型 / 计费单价。
 * 无记录时回落到 application.yml 的 aierp.deepseek.* / aierp.pricing.*。
 */
@Getter
@Setter
@TableName("ai_model_setting")
public class AiModelSettingEntity extends BaseEntity {

    /** OpenAI 兼容服务地址（不带结尾斜杠） */
    private String baseUrl;

    /** API Key（后端保存，出参掩码） */
    private String apiKey;

    /** 默认模型名 */
    private String model;

    /** 输入单价（元/百万 Token） */
    @TableField("input_cny_per_1m")
    private BigDecimal inputCnyPer1m;

    /** 输出单价（元/百万 Token） */
    @TableField("output_cny_per_1m")
    private BigDecimal outputCnyPer1m;
}
