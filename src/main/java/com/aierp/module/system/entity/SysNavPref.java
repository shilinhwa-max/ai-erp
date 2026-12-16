package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户级导航偏好：分组/模块的排序与隐藏（按用户隔离，不影响他人）。
 */
@Data
@TableName("sys_nav_pref")
public class SysNavPref {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    /** group|module */
    private String itemType;
    private String itemCode;
    private Integer sortNo;
    private Integer isHidden;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
