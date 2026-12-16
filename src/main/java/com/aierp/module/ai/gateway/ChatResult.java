package com.aierp.module.ai.gateway;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChatResult {

    private String content;
    private String toolCalls;
    private int tokensIn;
    private int tokensOut;
    private String model;
}
