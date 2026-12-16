package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模块字段定义（通用台账的表结构，用户可视化增删）。
 */
@Data
@TableName("sys_module_field")
public class SysModuleField {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String moduleCode;
    private String fieldKey;
    private String label;
    /** text|textarea|number|date|datetime|select|bool */
    private String fieldType;
    private String optionsJson;
    private String placeholder;
    private String defaultValue;
    private Integer isRequired;
    private Integer isTitle;
    private Integer width;
    private Integer sortNo;
    private Integer isSystem;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
