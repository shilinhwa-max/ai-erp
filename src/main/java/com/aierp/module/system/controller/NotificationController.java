package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.entity.NotificationEntity;
import com.aierp.module.system.service.NotificationService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "消息中心")
@RestController
@RequestMapping("/api/notification")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService service;

    @GetMapping
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<Page<NotificationEntity>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.page(CurrentUser.id(), type, status, page, size));
    }

    @GetMapping("/unread-count")
    public ApiResponse<Integer> unreadCount() {
        return ApiResponse.ok(service.unreadCount(CurrentUser.id()));
    }

    @PostMapping("/{id}/read")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> markRead(@PathVariable Long id) {
        service.markRead(id, CurrentUser.id());
        return ApiResponse.ok();
    }

    @PostMapping("/read-all")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> markAllRead() {
        service.markAllRead(CurrentUser.id());
        return ApiResponse.ok();
    }
}
