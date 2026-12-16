package com.aierp.module.system.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 用户自定义字段（自定义列）元数据：表头不够用时用户可扩展数据列。
 */
@Getter
@Setter
@TableName("sys_custom_field")
public class SysCustomField extends BaseEntity {

    private String tableKey;
    private String fieldKey;
    private String label;
    private String fieldType;
    private String optionsJson;
    private Integer isRequired;
    private String defaultValue;
    private Integer sortNo;
    private Integer isEnabled;
}
