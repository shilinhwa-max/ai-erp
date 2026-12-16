package com.aierp.module.print.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(name = "TemplateSaveReq", description = "打印模板保存请求")
public class TemplateSaveReq {

    @Schema(description = "模板编码（唯一，不填则自动生成）")
    private String code;

    @Schema(description = "模板名称", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Schema(description = "业务单据类型：pur_order/sal_order/mfg_order 等", requiredMode = Schema.RequiredMode.REQUIRED)
    private String bizType;

    @Schema(description = "纸张 A4/A5/Letter")
    private String paper;

    @Schema(description = "FreeMarker HTML 模板内容（模型字符串值已做 XML 转义，请勿叠加 ?html）", requiredMode = Schema.RequiredMode.REQUIRED)
    private String content;

    @Schema(description = "是否该业务类型默认模板")
    private Integer isDefault;

    @Schema(description = "状态 1 启用 0 停用")
    private Integer status;

    @Schema(description = "备注")
    private String remark;
}
