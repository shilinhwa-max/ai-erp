package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 模块/分组重命名请求 */
@Data
public class ModuleNameReq {

    @NotBlank(message = "名称不能为空")
    @Size(max = 20, message = "名称最长 20 个字")
    private String name;
}
