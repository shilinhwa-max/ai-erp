package com.aierp.module.system.service;

import com.aierp.module.system.entity.NotificationEntity;
import com.aierp.module.system.mapper.NotificationMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper mapper;

    public Page<NotificationEntity> page(Long userId, String type, String status, int pageNo, int pageSize) {
        LambdaQueryWrapper<NotificationEntity> w = new LambdaQueryWrapper<>();
        w.and(q -> q.eq(NotificationEntity::getUserId, userId).or().eq(NotificationEntity::getUserId, 0L));
        if (type != null && !type.isBlank()) {
            w.eq(NotificationEntity::getType, type);
        }
        if (status != null && !status.isBlank()) {
            w.eq(NotificationEntity::getStatus, status);
        }
        w.orderByDesc(NotificationEntity::getCreatedAt);
        return mapper.selectPage(new Page<>(pageNo, pageSize), w);
    }

    public int unreadCount(Long userId) {
        return mapper.countUnread(userId);
    }

    public void markRead(Long id, Long userId) {
        NotificationEntity e = mapper.selectById(id);
        if (e == null) return;
        // 只能标记发给自己的或广播的
        if (!e.getUserId().equals(userId) && e.getUserId() != 0L) return;
        e.setStatus("read");
        e.setReadAt(LocalDateTime.now());
        mapper.updateById(e);
    }

    public void markAllRead(Long userId) {
        mapper.markAllRead(userId);
    }

    public void send(Long userId, String type, String title, String content, String link) {
        NotificationEntity e = new NotificationEntity();
        e.setUserId(userId);
        e.setType(type);
        e.setTitle(title);
        e.setContent(content);
        e.setLink(link);
        e.setStatus("unread");
        mapper.insert(e);
    }
}
