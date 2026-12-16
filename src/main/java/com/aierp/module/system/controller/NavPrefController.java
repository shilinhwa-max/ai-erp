package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.NavOrderReq;
import com.aierp.module.system.service.NavPrefService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 导航排版：每个用户可自由调整分组/模块顺序、隐藏模块，互不影响。
 */
@Tag(name = "导航排版")
@RestController
@RequestMapping("/api/system/nav")
@PreAuthorize("isAuthenticated()")
public class NavPrefController {

    private final NavPrefService service;

    public NavPrefController(NavPrefService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> get() {
        return ApiResponse.ok(service.get());
    }

    @PutMapping
    public ApiResponse<Map<String, Object>> save(@RequestBody NavOrderReq req) {
        return ApiResponse.ok(service.save(req));
    }

    @DeleteMapping
    public ApiResponse<Map<String, Object>> reset() {
        return ApiResponse.ok(service.reset());
    }
}
