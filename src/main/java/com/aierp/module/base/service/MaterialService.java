package com.aierp.module.base.service;

import com.aierp.module.base.entity.MaterialEntity;
import com.aierp.module.base.mapper.MaterialMapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class MaterialService extends BaseMasterService<MaterialEntity, MaterialMapper> {

    public MaterialService(MaterialMapper mapper) {
        super(mapper);
    }

    @Override
    protected SFunction<MaterialEntity, String> codeColumn() {
        return MaterialEntity::getCode;
    }

    @Override
    protected SFunction<MaterialEntity, String> nameColumn() {
        return MaterialEntity::getName;
    }

    @Override
    protected SFunction<MaterialEntity, Integer> statusColumn() {
        return MaterialEntity::getStatus;
    }

    @Override
    protected SFunction<MaterialEntity, Long> idColumn() {
        return MaterialEntity::getId;
    }

    @Override
    protected void beforeSave(MaterialEntity entity, Long id) {
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }
        if (entity.getPrice() == null) {
            entity.setPrice(BigDecimal.ZERO);
        }
        if (entity.getCostPrice() == null) {
            entity.setCostPrice(BigDecimal.ZERO);
        }
        if (entity.getSafetyStock() == null) {
            entity.setSafetyStock(BigDecimal.ZERO);
        }
    }
}
