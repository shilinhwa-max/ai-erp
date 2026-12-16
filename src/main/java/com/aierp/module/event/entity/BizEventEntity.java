package com.aierp.module.event.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("biz_event")
public class BizEventEntity {

    @TableId
    private Long id;
    private String module;
    private String docType;
    private Long docId;
    private String action;
    private String summary;
    private String payload;
    private LocalDateTime occurredAt;
}
