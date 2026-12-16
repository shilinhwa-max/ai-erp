package com.aierp.module.event.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 事件订阅（V31）：监听指定 docType 的业务事件，POST 到目标地址。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("biz_event_subscription")
public class EventSubscriptionEntity extends BaseEntity {

    private String code;

    private String name;

    /** 监听的 docType 列表，逗号分隔；* 表示全部 */
    private String eventTypes;

    private String targetUrl;

    /** HMAC-SHA256 签名密钥（空=不签名） */
    private String secret;

    private Integer maxAttempts;

    /** 1 启用 0 停用 */
    private Integer status;

    private String remark;
}
