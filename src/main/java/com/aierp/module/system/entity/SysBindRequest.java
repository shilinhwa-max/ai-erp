package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_bind_request")
public class SysBindRequest {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String openid;
    private String unionid;
    private Long userId;
    /** 0待审批 1已通过 2已拒绝 */
    private Integer status;
    /** 1密码绑定 2管理员审批 */
    private Integer bindMode;
    private String nickname;
    private String avatarUrl;
    private Long approveBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
