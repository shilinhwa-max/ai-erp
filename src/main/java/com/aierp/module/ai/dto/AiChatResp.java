package com.aierp.module.ai.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AiChatResp {

    private Long conversationId;
    private String answer;
    private String evidence;
    /** C08：从证据中提取的计算口径（calc），随每次回答返回，保证口径可追溯。 */
    private String calc;
    private String confidence;
    private Integer tokensIn;
    private Integer tokensOut;
}
