package com.aierp.module.base.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.base.entity.AccountEntity;
import com.aierp.module.base.service.AccountService;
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

import java.util.List;

@Tag(name = "会计科目")
@RestController
@RequestMapping("/api/base/account")
@PreAuthorize("@authz.check('base:read')")
public class AccountController {

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping("/tree")
    public ApiResponse<List<AccountService.AccountNode>> tree(@RequestParam(required = false) Integer accountType) {
        return ApiResponse.ok(service.tree(accountType));
    }

    @GetMapping
    public ApiResponse<Page<AccountEntity>> list(@RequestParam(defaultValue = "1") long page,
                                                 @RequestParam(defaultValue = "20") long size,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) Integer status) {
        return ApiResponse.ok(service.page(page, size, keyword, status));
    }

    @GetMapping("/{id}")
    public ApiResponse<AccountEntity> get(@PathVariable Long id) {
        return ApiResponse.ok(service.getById(id));
    }

    @PostMapping
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Long> create(@RequestBody AccountEntity entity) {
        return ApiResponse.ok(service.save(entity, null));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Long> update(@PathVariable Long id, @RequestBody AccountEntity entity) {
        return ApiResponse.ok(service.save(entity, id));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok();
    }
}
