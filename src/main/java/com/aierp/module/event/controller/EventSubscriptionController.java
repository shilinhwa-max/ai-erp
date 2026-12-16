package com.aierp.module.event.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.event.entity.EventDeliveryEntity;
import com.aierp.module.event.entity.EventSubscriptionEntity;
import com.aierp.module.event.service.EventSubscriptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 事件订阅与投递管理（V31）。
 *
 * <ul>
 *   <li>GET    /api/events/subscriptions          订阅列表</li>
 *   <li>POST   /api/events/subscriptions          新建订阅</li>
 *   <li>PUT    /api/events/subscriptions/{id}     修改订阅（secret 空=保持）</li>
 *   <li>DELETE /api/events/subscriptions/{id}     删除订阅</li>
 *   <li>GET    /api/events/deliveries             投递记录（status/subscriptionId 过滤）</li>
 *   <li>POST   /api/events/deliveries/{id}/retry  手动重试</li>
 *   <li>GET    /api/events/deliveries/stats       按状态计数</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
public class EventSubscriptionController {

    private final EventSubscriptionService subscriptionService;

    @GetMapping("/subscriptions")
    @PreAuthorize("@authz.check('event:read')")
    public ApiResponse<List<EventSubscriptionEntity>> subscriptions() {
        List<EventSubscriptionEntity> list = subscriptionService.listSubscriptions();
        list.forEach(s -> s.setSecret(EventSubscriptionService.maskSecret(s.getSecret())));
        return ApiResponse.ok(list);
    }

    @PostMapping("/subscriptions")
    @PreAuthorize("@authz.check('event:write')")
    public ApiResponse<EventSubscriptionEntity> create(@RequestBody EventSubscriptionEntity req) {
        EventSubscriptionEntity saved = subscriptionService.saveSubscription(req);
        saved.setSecret(EventSubscriptionService.maskSecret(saved.getSecret()));
        return ApiResponse.ok(saved);
    }

    @PutMapping("/subscriptions/{id}")
    @PreAuthorize("@authz.check('event:write')")
    public ApiResponse<EventSubscriptionEntity> update(@PathVariable Long id,
                                                       @RequestBody EventSubscriptionEntity req) {
        EventSubscriptionEntity saved = subscriptionService.updateSubscription(id, req);
        saved.setSecret(EventSubscriptionService.maskSecret(saved.getSecret()));
        return ApiResponse.ok(saved);
    }

    @DeleteMapping("/subscriptions/{id}")
    @PreAuthorize("@authz.check('event:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        subscriptionService.deleteSubscription(id);
        return ApiResponse.ok();
    }

    @GetMapping("/deliveries")
    @PreAuthorize("@authz.check('event:read')")
    public ApiResponse<List<EventDeliveryEntity>> deliveries(
            @RequestParam(required = false) Long subscriptionId,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "200") int limit) {
        return ApiResponse.ok(subscriptionService.listDeliveries(subscriptionId, status, limit));
    }

    @PostMapping("/deliveries/{id}/retry")
    @PreAuthorize("@authz.check('event:write')")
    public ApiResponse<EventDeliveryEntity> retry(@PathVariable Long id) {
        return ApiResponse.ok(subscriptionService.manualRetry(id));
    }

    @GetMapping("/deliveries/stats")
    @PreAuthorize("@authz.check('event:read')")
    public ApiResponse<Map<Integer, Long>> stats() {
        return ApiResponse.ok(subscriptionService.deliveryStats());
    }
}
