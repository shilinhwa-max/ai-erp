package com.aierp.module.system.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/** IoT 设备接入（V30） */
@Getter
@Setter
@TableName("iot_device")
public class IotDeviceEntity extends BaseEntity {

    private String code;
    private String name;
    private String type;
    private String protocol;
    private String endpoint;
    private String status;
    private LocalDateTime lastSeenAt;
    private String remark;
}
