package com.aierp.module.base.service;

import com.aierp.common.base.BaseEntity;
import com.aierp.common.exception.BizException;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.transaction.annotation.Transactional;

public abstract class BaseMasterService<T extends BaseEntity, M extends BaseMapper<T>> {

    protected final M mapper;

    protected BaseMasterService(M mapper) {
        this.mapper = mapper;
    }

    protected abstract SFunction<T, String> codeColumn();

    protected abstract SFunction<T, String> nameColumn();

    protected abstract SFunction<T, Integer> statusColumn();

    protected abstract SFunction<T, Long> idColumn();

    public Page<T> page(long page, long size, String keyword, Integer status) {
        return mapper.selectPage(new Page<>(page, size),
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<T>()
                        .eq(status != null, statusColumn(), status)
                        .and(keyword != null && !keyword.isBlank(), w -> w
                                .like(codeColumn(), keyword)
                                .or()
                                .like(nameColumn(), keyword))
                        .orderByDesc(idColumn()));
    }

    public T getById(Long id) {
        return mapper.selectById(id);
    }

    @Transactional
    public Long save(T entity, Long id) {
        validate(entity);
        checkCodeUnique(codeColumn().apply(entity), id);
        beforeSave(entity, id);
        if (id == null) {
            mapper.insert(entity);
        } else {
            entity.setId(id);
            mapper.updateById(entity);
        }
        return entity.getId();
    }

    @Transactional
    public void delete(Long id) {
        mapper.deleteById(id);
    }

    protected void validate(T entity) {
        if (isBlank(codeColumn().apply(entity))) {
            throw new BizException(400, "编码不能为空");
        }
        if (isBlank(nameColumn().apply(entity))) {
            throw new BizException(400, "名称不能为空");
        }
    }

    protected void checkCodeUnique(String code, Long id) {
        Long count = mapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<T>()
                .eq(codeColumn(), code)
                .ne(id != null, idColumn(), id));
        if (count != null && count > 0) {
            throw new BizException(409, "编码已存在");
        }
    }

    protected void beforeSave(T entity, Long id) {
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
