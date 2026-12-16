package com.aierp.module.ai.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AiChatReq {

    @NotBlank(message = "scenario不能为空")
    private String scenario;

    @NotBlank(message = "message不能为空")
    private String message;

    /** 可选：续接已有会话 */
    private Long conversationId;
}
