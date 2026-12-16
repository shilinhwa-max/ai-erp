package com.aierp.module.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("inv_transfer_item")
public class InvTransferItemEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long transferId;
    private Integer lineNo;
    private Long materialId;
    private BigDecimal qty;
    private String batchNo;
    private BigDecimal unitCost;
    private BigDecimal amount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
