package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 行业启用/停用请求 */
@Data
public class IndustryEnableReq {

    @NotNull(message = "enabled 不能为空")
    private Boolean enabled;
}
