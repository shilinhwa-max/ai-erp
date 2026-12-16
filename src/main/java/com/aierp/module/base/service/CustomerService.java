package com.aierp.module.base.service;

import com.aierp.module.base.entity.CustomerEntity;
import com.aierp.module.base.mapper.CustomerMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class CustomerService extends BaseMasterService<CustomerEntity, CustomerMapper> {

    public CustomerService(CustomerMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<CustomerEntity, String> codeColumn() {
        return CustomerEntity::getCode;
    }

    @Override
    protected SFunction<CustomerEntity, String> nameColumn() {
        return CustomerEntity::getName;
    }

    @Override
    protected SFunction<CustomerEntity, Integer> statusColumn() {
        return CustomerEntity::getStatus;
    }

    @Override
    protected SFunction<CustomerEntity, Long> idColumn() {
        return CustomerEntity::getId;
    }

    @Override
    protected void beforeSave(CustomerEntity entity, Long id) {
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        if (entity.getCreditLimit() == null) {
            entity.setCreditLimit(BigDecimal.ZERO);
        }
        if (entity.getCreditDays() == null) {
            entity.setCreditDays(0);
        }
    }
}
