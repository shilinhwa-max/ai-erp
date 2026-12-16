package com.aierp.module.ai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * AI 主动经营建议（V18）：规则引擎扫描产出的建议（new/read/dismissed）。
 */
@Getter
@Setter
@TableName("ai_suggestion")
public class AiSuggestionEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String type;
    private String severity;
    private String title;
    private String content;
    private String evidenceJson;
    private String dedupKey;
    private String status;
    private String source;
    private String pushChannel;
    private LocalDateTime pushedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
