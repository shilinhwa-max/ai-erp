package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 模块字段定义（通用台账）请求 */
@Data
public class ModuleFieldReq {

    /** 已有字段传原 fieldKey；新字段留空由后端生成 */
    private String fieldKey;

    @NotBlank(message = "字段名称不能为空")
    @Size(max = 32, message = "字段名称最长 32 个字")
    private String label;

    /** text|textarea|number|date|datetime|select|bool */
    private String fieldType;

    private List<String> options;

    @Size(max = 60, message = "输入提示最长 60 个字")
    private String placeholder;

    private String defaultValue;

    private Boolean required;

    private Boolean title;

    private Integer width;

    private Integer sortNo;

    private Boolean system;
}
