package com.aierp.module.system.job;

import com.aierp.module.inventory.service.InventoryService;
import com.aierp.module.system.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 消息中心定时扫描：每日 09:00 生成经营预警通知。
 * 当前为广播模式（user_id=0），所有登录用户均可见。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationScanJob {

    private final NotificationService notificationService;
    private final InventoryService inventoryService;

    /** 每日 09:00 执行 */
    @Scheduled(cron = "0 0 9 * * ?")
    public void scan() {
        log.info("Notification scan started");
        stockAlert();
        log.info("Notification scan completed");
    }

    private void stockAlert() {
        try {
            List<Map<String, Object>> alerts = inventoryService.alerts();
            if (alerts == null || alerts.isEmpty()) return;
            for (Map<String, Object> a : alerts) {
                String name = String.valueOf(a.getOrDefault("materialName", "未知物料"));
                Object qty = a.get("qty");
                Object safety = a.get("safetyStock");
                notificationService.send(0L, "stock_alert",
                        "库存预警：" + name,
                        String.format("当前库存 %s，低于安全库存 %s，请及时补货。", qty, safety),
                        "/console.html#pane-inv");
            }
        } catch (Exception e) {
            log.warn("Stock alert scan failed", e);
        }
    }
}
