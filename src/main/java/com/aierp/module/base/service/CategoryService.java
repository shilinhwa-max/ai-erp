package com.aierp.module.base.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.CategoryEntity;
import com.aierp.module.base.mapper.CategoryMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CategoryService extends BaseMasterService<CategoryEntity, CategoryMapper> {

    public CategoryService(CategoryMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<CategoryEntity, String> codeColumn() {
        return CategoryEntity::getCode;
    }

    @Override
    protected SFunction<CategoryEntity, String> nameColumn() {
        return CategoryEntity::getName;
    }

    @Override
    protected SFunction<CategoryEntity, Integer> statusColumn() {
        return CategoryEntity::getStatus;
    }

    @Override
    protected SFunction<CategoryEntity, Long> idColumn() {
        return CategoryEntity::getId;
    }

    @Override
    protected void validate(CategoryEntity entity) {
        super.validate(entity);
        if (entity.getType() == null) {
            entity.setType(1);
        }
    }

    public List<CategoryNode> tree(Integer type) {
        List<CategoryEntity> all = mapper.selectList(new LambdaQueryWrapper<CategoryEntity>()
                .eq(type != null, CategoryEntity::getType, type)
                .orderByAsc(CategoryEntity::getId));
        Map<Long, List<CategoryEntity>> children = all.stream()
                .filter(c -> c.getParentId() != null)
                .collect(Collectors.groupingBy(CategoryEntity::getParentId));
        List<CategoryNode> roots = new ArrayList<>();
        for (CategoryEntity c : all) {
            if (c.getParentId() == null || all.stream().noneMatch(p -> p.getId().equals(c.getParentId()))) {
                roots.add(toNode(c, children));
            }
        }
        return roots;
    }

    private CategoryNode toNode(CategoryEntity c, Map<Long, List<CategoryEntity>> children) {
        CategoryNode node = new CategoryNode();
        node.id = c.getId();
        node.parentId = c.getParentId();
        node.code = c.getCode();
        node.name = c.getName();
        node.type = c.getType();
        node.status = c.getStatus();
        node.children = children.getOrDefault(c.getId(), List.of()).stream()
                .map(ch -> toNode(ch, children)).collect(Collectors.toList());
        return node;
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Long children = mapper.selectCount(new LambdaQueryWrapper<CategoryEntity>()
                .eq(CategoryEntity::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException(409, "存在下级分类，禁止删除");
        }
        super.delete(id);
    }

    public static class CategoryNode {
        public Long id;
        public Long parentId;
        public String code;
        public String name;
        public Integer type;
        public Integer status;
        public List<CategoryNode> children;
    }
}
