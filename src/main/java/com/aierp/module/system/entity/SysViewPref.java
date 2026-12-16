package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表格视图偏好（P0 用户自定义表格）。
 * 个人偏好低价值数据：硬删除、无审计；create_time/update_time 由数据库默认值维护。
 */
@Data
@TableName("sys_view_pref")
public class SysViewPref {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String tableKey;
    private String name;
    private String configJson;
    /** 1=当前生效视图 */
    private Integer isDefault;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
