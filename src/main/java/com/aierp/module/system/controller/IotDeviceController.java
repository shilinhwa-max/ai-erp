package com.aierp.module.system.controller;

import com.aierp.common.web.BaseSystemLedgerController;
import com.aierp.module.system.entity.IotDeviceEntity;
import com.aierp.module.system.mapper.IotDeviceMapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "IoT 设备接入")
@RestController
@RequestMapping("/api/system/iot-device")
public class IotDeviceController extends BaseSystemLedgerController<IotDeviceEntity> {

    private final IotDeviceMapper baseMapper;

    public IotDeviceController(IotDeviceMapper baseMapper) {
        this.baseMapper = baseMapper;
    }

    @Override
    protected BaseMapper<IotDeviceEntity> baseMapper() {
        return baseMapper;
    }

    @Override
    protected String[] keywordColumns() {
        return new String[] {"code", "name"};
    }
}
