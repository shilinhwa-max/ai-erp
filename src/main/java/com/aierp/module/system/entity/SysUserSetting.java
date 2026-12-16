package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户界面设置（主题 / 密度 / 强调色等 key-value）。
 */
@Data
@TableName("sys_user_setting")
public class SysUserSetting {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String settingKey;
    private String settingValue;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
