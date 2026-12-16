package com.aierp.module.print.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 打印模板定义（FreeMarker HTML → HTML / PDF）。
 */
@Getter
@Setter
@TableName("print_template")
public class PrintTemplateEntity extends BaseEntity {

    private String code;

    private String name;

    private String bizType;

    private String paper;

    private String content;

    private Integer isDefault;

    private Integer status;

    private String remark;
}
