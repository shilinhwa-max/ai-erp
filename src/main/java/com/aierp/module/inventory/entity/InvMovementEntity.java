package com.aierp.module.inventory.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("inv_movement")
public class InvMovementEntity {

    @TableId
    private Long id;
    private String docType;
    private Long docId;
    private Integer direction;
    private Long warehouseId;
    private Long materialId;
    private String batchNo;
    private BigDecimal qty;
    private BigDecimal unitCost;
    private BigDecimal totalCost;
    private LocalDateTime movedAt;
    private Long createBy;
}
