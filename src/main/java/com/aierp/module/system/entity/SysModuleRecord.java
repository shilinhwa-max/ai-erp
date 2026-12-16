package com.aierp.module.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通用台账记录：任意模块的内容载体（data_json 存字段值）。
 */
@Data
@TableName("sys_module_record")
public class SysModuleRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String moduleCode;
    private String title;
    /** open/doing/done/closed */
    private String status;
    private String dataJson;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
