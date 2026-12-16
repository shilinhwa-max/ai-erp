package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模块分组（名称用户可自定义）。注册表数据：无逻辑删除，create_time/update_time 数据库维护。
 */
@Data
@TableName("sys_module_group")
public class SysModuleGroup {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String groupCode;
    /** 所属行业编码（NULL=通用分组） */
    private String industryCode;
    private String name;
    /** 用户自定义名称（非空时优先展示） */
    private String customName;
    private String icon;
    private Integer sortNo;
    /** 1=单项分组（首页） */
    private Integer isSolo;
    private Integer isEnabled;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
