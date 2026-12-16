package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.ModuleCreateReq;
import com.aierp.module.system.dto.ModuleNameReq;
import com.aierp.module.system.dto.ModuleSettingsReq;
import com.aierp.module.system.service.ModuleRegistryService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 模块注册表：全量框架菜单树（读对所有登录用户开放；改名/显隐/自定义增删需 module:manage）。
 */
@Tag(name = "模块注册表")
@RestController
@RequestMapping("/api/system/modules")
public class ModuleController {

    private final ModuleRegistryService service;

    public ModuleController(ModuleRegistryService service) {
        this.service = service;
    }

    @GetMapping("/tree")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> tree() {
        return ApiResponse.ok(service.tree());
    }

    @GetMapping("/custom")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<Map<String, Object>>> customList() {
        return ApiResponse.ok(service.customModules());
    }

    @PostMapping
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> create(@Valid @RequestBody ModuleCreateReq req) {
        return ApiResponse.ok(service.createCustom(req));
    }

    @DeleteMapping("/{code}")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> deleteCustom(@PathVariable String code) {
        return ApiResponse.ok(service.deleteCustom(code));
    }

    @PutMapping("/{code}/name")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> rename(@PathVariable String code,
                                                   @Valid @RequestBody ModuleNameReq req) {
        return ApiResponse.ok(service.rename(code, req.getName()));
    }

    @PutMapping("/{code}/name/reset")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> resetName(@PathVariable String code) {
        return ApiResponse.ok(service.resetName(code));
    }

    @PutMapping("/groups/{groupCode}/name")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> renameGroup(@PathVariable String groupCode,
                                                        @Valid @RequestBody ModuleNameReq req) {
        return ApiResponse.ok(service.renameGroup(groupCode, req.getName()));
    }

    @PutMapping("/{code}/settings")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> settings(@PathVariable String code,
                                                     @RequestBody ModuleSettingsReq req) {
        return ApiResponse.ok(service.updateSettings(code, req));
    }
}
