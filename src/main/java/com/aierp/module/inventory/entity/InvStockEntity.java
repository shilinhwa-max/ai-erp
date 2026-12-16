package com.aierp.module.inventory.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableName;

@Getter
@Setter
@TableName("inv_stock")
public class InvStockEntity {

    @TableId
    private Long id;
    private Long warehouseId;
    private Long materialId;
    private BigDecimal qty;
    private BigDecimal avgCost;
    private LocalDateTime updateTime;
}
