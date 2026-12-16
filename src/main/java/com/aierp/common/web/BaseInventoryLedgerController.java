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

/** inventory 域台账 CRUD 基类（V30）：子类只给 mapper 与模糊搜索列。 */
public abstract class BaseInventoryLedgerController<T extends BaseEntity> {

    protected abstract BaseMapper<T> baseMapper();

    protected abstract String[] keywordColumns();

    @GetMapping
    @PreAuthorize("@authz.check('inventory:read')")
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
    @PreAuthorize("@authz.check('inventory:read')")
    public ApiResponse<T> get(@PathVariable Long id) {
        return ApiResponse.ok(baseMapper().selectById(id));
    }

    @PostMapping
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Long> create(@RequestBody T entity) {
        entity.setId(null);
        baseMapper().insert(entity);
        return ApiResponse.ok(entity.getId());
    }

    @PutMapping("/{id}")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Void> update(@PathVariable Long id, @RequestBody T entity) {
        entity.setId(id);
        baseMapper().updateById(entity);
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authz.check('inventory:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        baseMapper().deleteById(id);
        return ApiResponse.ok();
    }
}
