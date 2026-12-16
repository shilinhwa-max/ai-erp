package com.aierp.module.base.service;

import com.aierp.module.base.entity.SupplierEntity;
import com.aierp.module.base.mapper.SupplierMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;

@Service
public class SupplierService extends BaseMasterService<SupplierEntity, SupplierMapper> {

    public SupplierService(SupplierMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<SupplierEntity, String> codeColumn() {
        return SupplierEntity::getCode;
    }

    @Override
    protected SFunction<SupplierEntity, String> nameColumn() {
        return SupplierEntity::getName;
    }

    @Override
    protected SFunction<SupplierEntity, Integer> statusColumn() {
        return SupplierEntity::getStatus;
    }

    @Override
    protected SFunction<SupplierEntity, Long> idColumn() {
        return SupplierEntity::getId;
    }

    @Override
    protected void beforeSave(SupplierEntity entity, Long id) {
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        if (entity.getPaymentDays() == null) {
            entity.setPaymentDays(0);
        }
    }
}
