package com.aierp.module.base.service;

import com.aierp.common.exception.BizException;
import com.aierp.module.base.entity.AccountEntity;
import com.aierp.module.base.mapper.AccountMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AccountService extends BaseMasterService<AccountEntity, AccountMapper> {

    public AccountService(AccountMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<AccountEntity, String> codeColumn() {
        return AccountEntity::getCode;
    }

    @Override
    protected SFunction<AccountEntity, String> nameColumn() {
        return AccountEntity::getName;
    }

    @Override
    protected SFunction<AccountEntity, Integer> statusColumn() {
        return AccountEntity::getStatus;
    }

    @Override
    protected SFunction<AccountEntity, Long> idColumn() {
        return AccountEntity::getId;
    }

    @Override
    protected void beforeSave(AccountEntity entity, Long id) {
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        if (entity.getDirection() == null) {
            entity.setDirection(1);
        }
        if (entity.getAccountType() == null) {
            entity.setAccountType(1);
        }
        if (entity.getIsLeaf() == null) {
            entity.setIsLeaf(1);
        }
    }

    public List<AccountNode> tree(Integer accountType) {
        List<AccountEntity> all = mapper.selectList(new LambdaQueryWrapper<AccountEntity>()
                .eq(accountType != null, AccountEntity::getAccountType, accountType)
                .orderByAsc(AccountEntity::getCode));
        Map<Long, List<AccountEntity>> children = all.stream()
                .filter(a -> a.getParentId() != null)
                .collect(Collectors.groupingBy(AccountEntity::getParentId));
        List<AccountNode> roots = new ArrayList<>();
        for (AccountEntity a : all) {
            if (a.getParentId() == null || all.stream().noneMatch(p -> p.getId().equals(a.getParentId()))) {
                roots.add(toNode(a, children));
            }
        }
        return roots;
    }

    private AccountNode toNode(AccountEntity a, Map<Long, List<AccountEntity>> children) {
        AccountNode node = new AccountNode();
        node.id = a.getId();
        node.parentId = a.getParentId();
        node.code = a.getCode();
        node.name = a.getName();
        node.direction = a.getDirection();
        node.accountType = a.getAccountType();
        node.isLeaf = a.getIsLeaf();
        node.status = a.getStatus();
        node.children = children.getOrDefault(a.getId(), List.of()).stream()
                .map(ch -> toNode(ch, children)).collect(Collectors.toList());
        return node;
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Long children = mapper.selectCount(new LambdaQueryWrapper<AccountEntity>()
                .eq(AccountEntity::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException(409, "存在下级科目，禁止删除");
        }
        super.delete(id);
    }

    public static class AccountNode {
        public Long id;
        public Long parentId;
        public String code;
        public String name;
        public Integer direction;
        public Integer accountType;
        public Integer isLeaf;
        public Integer status;
        public List<AccountNode> children;
    }
}
