package com.aierp.module.purchase.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 采购退货单保存请求（退货出库；成本按当前移动平均口径核算，不追溯原单） */
@Getter
@Setter
public class PurReturnSaveReq {

    @NotNull(message = "供应商不能为空")
    private Long supplierId;

    @NotNull(message = "仓库不能为空")
    private Long warehouseId;

    private LocalDate returnDate;

    private String remark;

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
        @DecimalMin(value = "0.0001", message = "数量必须大于 0")
        private BigDecimal qty;

        private BigDecimal price;

        private String batchNo;

        private String remark;
    }
}
