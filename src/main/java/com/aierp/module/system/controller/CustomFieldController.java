package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.CustomFieldCreateReq;
import com.aierp.module.system.dto.CustomFieldUpdateReq;
import com.aierp.module.system.service.CustomFieldService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 用户自定义列（列不够时可添加列）。
 * 所有写操作返回该表格最新字段清单，前端一次刷新。
 */
@Tag(name = "自定义列")
@RestController
@RequestMapping("/api/system/custom-fields")
@PreAuthorize("@authz.check('viewpref:use')")
public class CustomFieldController {

    private final CustomFieldService service;

    public CustomFieldController(CustomFieldService service) {
        this.service = service;
    }

    @GetMapping("/{tableKey}")
    public ApiResponse<Map<String, Object>> list(@PathVariable String tableKey) {
        return ApiResponse.ok(service.list(tableKey));
    }

    @PostMapping("/{tableKey}")
    public ApiResponse<Map<String, Object>> create(@PathVariable String tableKey,
                                                   @RequestBody CustomFieldCreateReq req) {
        return ApiResponse.ok(service.create(tableKey, req));
    }

    @PutMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id,
                                                   @RequestBody CustomFieldUpdateReq req) {
        return ApiResponse.ok(service.update(id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Map<String, Object>> delete(@PathVariable Long id) {
        return ApiResponse.ok(service.delete(id));
    }
}
