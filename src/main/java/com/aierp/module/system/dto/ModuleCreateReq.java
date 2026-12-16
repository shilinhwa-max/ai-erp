package com.aierp.module.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 新建自定义模块请求 */
@Data
public class ModuleCreateReq {

    @NotBlank(message = "名称不能为空")
    @Size(max = 20, message = "名称最长 20 个字")
    private String name;

    @NotBlank(message = "请选择所属分组")
    private String groupCode;

    /** 可选：关联行业（NULL/空=通用） */
    private String industryCode;

    /** 可选：原型模板（默认 doc） */
    private String template;

    @Size(max = 255, message = "描述最长 255 个字")
    private String description;
}
