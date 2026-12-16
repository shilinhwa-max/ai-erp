package com.aierp.module.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class PurOrderSaveReq {

    @NotNull(message = "供应商不能为空")
    private Long supplierId;

    @NotNull(message = "仓库不能为空")
    private Long warehouseId;

    private LocalDate orderDate;

    private LocalDate expectDate;

    private String remark;

    private java.math.BigDecimal taxRate;

    /** 自定义字段值（key=field_key） */
    private java.util.Map<String, Object> ext;

    @NotEmpty(message = "明细不能为空")
    @Valid
    private List<Item> items;

    @Getter
    @Setter
    public static class Item {

        @NotNull(message = "物料不能为空")
        private Long materialId;

        @NotNull(message = "数量不能为空")
        private BigDecimal qty;

        private BigDecimal price;

        private String remark;
    }
}
