package com.aierp.module.base.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.service.MaterialService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "物料")
@RestController
@RequestMapping("/api/base/material")
@PreAuthorize("@authz.check('base:read')")
public class MaterialController {

    private final MaterialService service;

    public MaterialController(MaterialService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<Page<MaterialEntity>> list(@RequestParam(defaultValue = "1") long page,
                                                  @RequestParam(defaultValue = "20") long size,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) Integer status) {
        return ApiResponse.ok(service.page(page, size, keyword, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<MaterialEntity> get(@PathVariable Long id) {
        return ApiResponse.ok(service.getById(id));
    }

    @PostMapping
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Long> create(@RequestBody MaterialEntity entity) {
        return ApiResponse.ok(service.save(entity, null));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Long> update(@PathVariable Long id, @RequestBody MaterialEntity entity) {
        return ApiResponse.ok(service.save(entity, id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok();
    }
}
