package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 模块注册表（对标框架全量菜单树，名称用户可自定义）。
 */
@Data
@TableName("sys_module")
public class SysModule {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String moduleCode;
    private String groupCode;
    /** 所属行业编码（NULL=通用模块） */
    private String industryCode;
    private String name;
    /** 用户自定义名称（非空时优先展示） */
    private String customName;
    /** own 自研 / int 集成对接 / opt 按需启用 */
    private String kind;
    /** 1=标准模块（框架基线） */
    private Integer isStd;
    /** 1=用户自定义模块 */
    private Integer isCustom;
    /** 原型模板：bespoke/doc/mst/cfg/ana/rpt/led/flow/gw */
    private String template;
    private String description;
    /** 关键流程 JSON 数组 */
    private String flowJson;
    private Integer sortNo;
    private Integer isEnabled;
    private Integer isVisible;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
