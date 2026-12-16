package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.service.DashboardService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "经营控制台")
@RestController
@RequestMapping("/api/dashboard")
@PreAuthorize("@authz.check('report:read')")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary() {
        return ApiResponse.ok(dashboardService.summary());
    }

    @GetMapping("/trend")
    public ApiResponse<List<Map<String, Object>>> trend(@RequestParam(defaultValue = "7") int days) {
        return ApiResponse.ok(dashboardService.salesTrend(days));
    }

    @GetMapping("/customer-rank")
    public ApiResponse<List<Map<String, Object>>> customerRank() {
        return ApiResponse.ok(dashboardService.customerRank());
    }
}
