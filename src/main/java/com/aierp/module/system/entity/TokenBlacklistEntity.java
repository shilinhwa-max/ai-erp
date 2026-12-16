package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_token_blacklist")
public class TokenBlacklistEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String jti;

    private LocalDateTime expireAt;

    private LocalDateTime createdAt;
}
