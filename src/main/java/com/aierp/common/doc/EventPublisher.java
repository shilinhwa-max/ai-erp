package com.aierp.common.doc;

import com.aierp.module.event.entity.BizEventEntity;
import com.aierp.module.event.mapper.BizEventMapper;
import com.aierp.module.event.service.EventSubscriptionService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 业务事件发布器：单据状态变化落 biz_event，AI/小程序/控制台统一订阅。
 *
 * <p>V31 起发布后同步注册投递记录（随本事务落库），并在事务提交后触发首次投递尝试，
 * 保证「事务回滚不投递、投递不阻塞业务线程超过一次 HTTP 超时」。</p>
 */
@Component
public class EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(EventPublisher.class);

    private final BizEventMapper eventMapper;
    private final ObjectMapper objectMapper;
    private final EventSubscriptionService subscriptionService;

    public EventPublisher(BizEventMapper eventMapper, ObjectMapper objectMapper,
                          EventSubscriptionService subscriptionService) {
        this.eventMapper = eventMapper;
        this.objectMapper = objectMapper;
        this.subscriptionService = subscriptionService;
    }

    public void publish(String module, String docType, Long docId,
                        String action, String summary, Map<String, Object> payload) {
        BizEventEntity event = new BizEventEntity();
        event.setModule(module);
        event.setDocType(docType);
        event.setDocId(docId);
        event.setAction(action);
        event.setSummary(summary);
        event.setOccurredAt(LocalDateTime.now());
        try {
            event.setPayload(payload == null ? null : objectMapper.writeValueAsString(payload));
        } catch (JsonProcessingException e) {
            log.warn("事件 payload 序列化失败 doc={}-{}", docType, docId, e);
            event.setPayload(null);
        }
        eventMapper.insert(event);
        try {
            subscriptionService.registerDeliveries(event);
        } catch (Exception e) {
            // 订阅投递注册失败不得影响业务发布链路
            log.warn("事件投递注册失败 event={}", event.getId(), e);
        }
    }
}
