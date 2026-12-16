package com.aierp.module.sale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

@Data
@TableName("sal_return")
public class SalReturnEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String docNo;
    private Long customerId;
    private Long warehouseId;
    private LocalDate returnDate;
    private String status;
    private String remark;
    private String extJson;

    @TableField(exist = false)
    private Map<String, Object> ext;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
