package com.aierp.module.inventory.dto;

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
public class StocktakeSaveReq {

    @NotNull(message = "仓库不能为空")
    private Long warehouseId;

    private LocalDate stocktakeDate;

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

        /** 实盘数量；账面数量由系统在保存时快照 */
        @NotNull(message = "实盘数量不能为空")
        private BigDecimal actualQty;

        private String batchNo;

        private String remark;
    }
}
