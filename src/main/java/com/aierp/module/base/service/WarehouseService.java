package com.aierp.module.base.service;

import com.aierp.module.base.entity.WarehouseEntity;
import com.aierp.module.base.mapper.WarehouseMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;

@Service
public class WarehouseService extends BaseMasterService<WarehouseEntity, WarehouseMapper> {

    public WarehouseService(WarehouseMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<WarehouseEntity, String> codeColumn() {
        return WarehouseEntity::getCode;
    }

    @Override
    protected SFunction<WarehouseEntity, String> nameColumn() {
        return WarehouseEntity::getName;
    }

    @Override
    protected SFunction<WarehouseEntity, Integer> statusColumn() {
        return WarehouseEntity::getStatus;
    }

    @Override
    protected SFunction<WarehouseEntity, Long> idColumn() {
        return WarehouseEntity::getId;
    }

    @Override
    protected void beforeSave(WarehouseEntity entity, Long id) {
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
    }
}
