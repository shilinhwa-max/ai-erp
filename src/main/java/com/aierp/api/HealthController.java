package com.aierp.api;

import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.AuthUser;
import com.aierp.common.security.CurrentUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    @GetMapping("/health")
    public ApiResponse<String> health() {
        return ApiResponse.ok("UP");
    }

    /**
     * 需要登录：用于验证 JWT 链路
     */
    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        AuthUser user = CurrentUser.get();
        return ApiResponse.ok(Map.of(
                "id", user.id(),
                "username", user.username(),
                "roles", user.roles()));
    }
}
