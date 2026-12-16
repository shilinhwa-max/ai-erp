package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.IndustryEnableReq;
import com.aierp.module.system.service.IndustryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 行业方案：行业列表读对所有登录用户开放；启用/停用需 module:manage。
 */
@Tag(name = "行业方案")
@RestController
@RequestMapping("/api/system/industries")
public class IndustryController {

    private final IndustryService service;

    public IndustryController(IndustryService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> list() {
        return ApiResponse.ok(service.list());
    }

    @PutMapping("/{code}/enable")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> enable(@PathVariable String code,
                                                   @Valid @RequestBody IndustryEnableReq req) {
        return ApiResponse.ok(service.enable(code, Boolean.TRUE.equals(req.getEnabled())));
    }
}
