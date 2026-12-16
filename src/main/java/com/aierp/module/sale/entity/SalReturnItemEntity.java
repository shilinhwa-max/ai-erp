package com.aierp.module.sale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("sal_return_item")
public class SalReturnItemEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long returnId;
    private Integer lineNo;
    private Long materialId;
    private BigDecimal qty;
    private BigDecimal price;
    private String batchNo;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
