package com.aierp.module.ai.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 模型设置保存请求。apiKey 为空字符串表示"保持原值不变"（GET 出参为掩码，无法回传真实值）。
 */
@Data
@Schema(name = "AiModelSettingSaveReq", description = "模型设置保存请求")
public class AiModelSettingSaveReq {

    @Schema(description = "OpenAI 兼容服务地址（http/https，不带结尾斜杠）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "服务地址不能为空")
    private String baseUrl;

    @Schema(description = "API Key；空字符串=保持原值不变")
    private String apiKey;

    @Schema(description = "默认模型名", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "模型不能为空")
    private String model;

    @Schema(description = "输入单价（元/百万 Token）")
    @DecimalMin(value = "0", message = "输入单价不能为负")
    private BigDecimal inputCnyPer1m;

    @Schema(description = "输出单价（元/百万 Token）")
    @DecimalMin(value = "0", message = "输出单价不能为负")
    private BigDecimal outputCnyPer1m;
}
