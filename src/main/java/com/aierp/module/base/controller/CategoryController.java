package com.aierp.module.base.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.base.entity.CategoryEntity;
import com.aierp.module.base.service.CategoryService;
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

import java.util.List;

@Tag(name = "分类")
@RestController
@RequestMapping("/api/base/category")
@PreAuthorize("@authz.check('base:read')")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping("/tree")
    public ApiResponse<List<CategoryService.CategoryNode>> tree(@RequestParam(required = false) Integer type) {
        return ApiResponse.ok(service.tree(type));
    }

    @GetMapping("/{id}")
    public ApiResponse<CategoryEntity> get(@PathVariable Long id) {
        return ApiResponse.ok(service.getById(id));
    }

    @PostMapping
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Long> create(@RequestBody CategoryEntity entity) {
        return ApiResponse.ok(service.save(entity, null));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Long> update(@PathVariable Long id, @RequestBody CategoryEntity entity) {
        return ApiResponse.ok(service.save(entity, id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok();
    }
}
