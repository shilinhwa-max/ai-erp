package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_role_perm")
public class SysRolePerm {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long roleId;
    private String permCode;
    private LocalDateTime createTime;
}
