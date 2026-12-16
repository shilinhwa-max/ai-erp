package com.aierp.module.ai.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

/** 结构化意图解析请求（P4b）。 */
@Getter
@Setter
public class IntentParseReq {

    @NotBlank(message = "text不能为空")
    private String text;
}
