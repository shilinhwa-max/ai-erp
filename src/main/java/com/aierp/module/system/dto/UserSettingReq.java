package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 用户界面设置请求（key-value） */
@Data
public class UserSettingReq {

    @NotBlank(message = "设置项不能为空")
    private String key;

    private String value;
}
