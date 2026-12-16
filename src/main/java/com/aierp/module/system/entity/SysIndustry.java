package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 行业字典（行业专用模块包：启用后其模块进入导航，可随时停用）。
 */
@Data
@TableName("sys_industry")
public class SysIndustry {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String industryCode;
    private String name;
    /** 行业分类：制造业 / 商贸流通 / 现代服务 / 现代农业与能源 */
    private String category;
    private String icon;
    private String description;
    private Integer sortNo;
    /** 1=已启用 */
    private Integer isEnabled;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
