package com.aierp.module.event.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 事件投递记录（V31）：status 0 待投递 / 1 成功 / 2 失败待重试 / 3 死信。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("biz_event_delivery")
public class EventDeliveryEntity extends BaseEntity {

    public static final int ST_PENDING = 0;
    public static final int ST_SUCCESS = 1;
    public static final int ST_RETRYING = 2;
    public static final int ST_DEAD = 3;

    private Long subscriptionId;

    private String subscriptionName;

    private Long eventId;

    private String eventType;

    private String eventAction;

    private String payload;

    private Integer status;

    private Integer attempts;

    private Integer maxAttempts;

    private LocalDateTime nextRetryAt;

    private String lastError;

    private Integer responseCode;

    private LocalDateTime deliveredAt;
}
