package com.aierp.common.web;

import com.aierp.common.base.BaseEntity;
import com.aierp.common.response.ApiResponse;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 人事台账 CRUD 基类（V29）。
 * 注意：不能继承 {@link BaseMfgLedgerController} —— Spring Security 会在方法层级上合并注解，
 * 父子各带一个 @PreAuthorize 会抛 AnnotationConfigurationException，故此处独立实现。
 */
public abstract class BaseHrLedgerController<T extends BaseEntity> {

    protected abstract BaseMapper<T> baseMapper();

    /** 关键字模糊匹配的列名（下划线风格） */
    protected abstract String[] keywordColumns();

    @GetMapping
    @PreAuthorize("@authz.check('hr:read')")
    public ApiResponse<Page<T>> list(@RequestParam(defaultValue = "1") long page,
                                     @RequestParam(defaultValue = "50") long size,
                                     @RequestParam(required = false) String keyword) {
        QueryWrapper<T> w = new QueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            String[] cols = keywordColumns();
            w.and(x -> {
                for (int i = 0; i < cols.length; i++) {
                    if (i == 0) {
                        x.like(cols[i], kw);
                    } else {
                        x.or().like(cols[i], kw);
                    }
                }
            });
        }
        w.orderByDesc("id");
        return ApiResponse.ok(baseMapper().selectPage(new Page<>(page, size), w));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@authz.check('hr:read')")
    public ApiResponse<T> get(@PathVariable Long id) {
        return ApiResponse.ok(baseMapper().selectById(id));
    }

    @PostMapping
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Long> create(@RequestBody T entity) {
        entity.setId(null);
        baseMapper().insert(entity);
        return ApiResponse.ok(entity.getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> update(@PathVariable Long id, @RequestBody T entity) {
        entity.setId(id);
        baseMapper().updateById(entity);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('hr:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        baseMapper().deleteById(id);
        return ApiResponse.ok();
    }
}
