package com.aierp.module.system;

import com.aierp.module.system.entity.NotificationEntity;
import com.aierp.module.system.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.jdbc.Sql;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Sql(scripts = "/sql/clean-notification.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
class NotificationServiceTest {

    @Autowired
    NotificationService service;

    @Test
    void sendAndQuery() {
        service.send(1L, "system", "测试标题", "测试内容", "/test");
        var page = service.page(1L, null, null, 1, 10);
        assertEquals(1, page.getTotal());
        NotificationEntity n = page.getRecords().get(0);
        assertEquals("测试标题", n.getTitle());
        assertEquals("unread", n.getStatus());
    }

    @Test
    void unreadCountAndMarkRead() {
        service.send(1L, "system", "A", "", null);
        service.send(1L, "system", "B", "", null);
        assertEquals(2, service.unreadCount(1L));

        var page = service.page(1L, null, "unread", 1, 10);
        Long id = page.getRecords().get(0).getId();
        service.markRead(id, 1L);
        assertEquals(1, service.unreadCount(1L));
    }

    @Test
    void markAllRead() {
        service.send(1L, "system", "A", "", null);
        service.send(1L, "alert", "B", "", null);
        service.markAllRead(1L);
        assertEquals(0, service.unreadCount(1L));
    }

    @Test
    void broadcastVisibleToUser() {
        service.send(0L, "system", "广播", "广播内容", null);
        var page = service.page(5L, null, null, 1, 10);
        assertEquals(1, page.getTotal());
    }
}
