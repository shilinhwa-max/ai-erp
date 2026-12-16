package com.aierp.module.base.service;

import com.aierp.module.base.entity.UnitEntity;
import com.aierp.module.base.mapper.UnitMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;

@Service
public class UnitService extends BaseMasterService<UnitEntity, UnitMapper> {

    public UnitService(UnitMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<UnitEntity, String> codeColumn() {
        return UnitEntity::getCode;
    }

    @Override
    protected SFunction<UnitEntity, String> nameColumn() {
        return UnitEntity::getName;
    }

    @Override
    protected SFunction<UnitEntity, Integer> statusColumn() {
        return UnitEntity::getStatus;
    }

    @Override
    protected SFunction<UnitEntity, Long> idColumn() {
        return UnitEntity::getId;
    }

    @Override
    protected void beforeSave(UnitEntity entity, Long id) {
        if (entity.getDecimals() == null) {
            entity.setDecimals(0);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
    }
}
