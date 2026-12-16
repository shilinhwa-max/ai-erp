package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.UserSettingReq;
import com.aierp.module.system.service.UserSettingService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 用户界面设置：主题、密度、强调色等个人偏好（登录即可读写）。
 */
@Tag(name = "用户界面设置")
@RestController
@RequestMapping("/api/system/settings")
@PreAuthorize("isAuthenticated()")
public class UserSettingController {

    private final UserSettingService service;

    public UserSettingController(UserSettingService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> all() {
        return ApiResponse.ok(service.all());
    }

    @PutMapping
    public ApiResponse<Map<String, Object>> save(@Valid @RequestBody UserSettingReq req) {
        return ApiResponse.ok(service.save(req));
    }
}
