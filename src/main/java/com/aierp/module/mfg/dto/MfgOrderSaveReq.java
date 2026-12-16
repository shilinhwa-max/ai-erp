package com.aierp.module.mfg.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@Getter
@Setter
public class MfgOrderSaveReq {

    @NotNull(message = "产出成品不能为空")
    private Long materialId;

    /** 不传则自动取该成品已启用的 BOM */
    private Long bomId;

    @NotNull(message = "计划产量不能为空")
    @DecimalMin(value = "0.0001", message = "计划产量必须大于 0")
    private BigDecimal planQty;

    @NotNull(message = "领料仓不能为空")
    private Long warehouseId;

    @NotNull(message = "完工入库仓不能为空")
    private Long targetWarehouseId;

    private LocalDate planStartDate;
    private LocalDate planEndDate;
    private String remark;
    private Map<String, Object> ext;
}
