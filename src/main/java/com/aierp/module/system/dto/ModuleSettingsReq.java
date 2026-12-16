package com.aierp.module.system.dto;

import lombok.Data;

/** 模块显隐/启用设置请求（至少一项非空） */
@Data
public class ModuleSettingsReq {

    private Boolean visible;
    private Boolean enabled;
}
