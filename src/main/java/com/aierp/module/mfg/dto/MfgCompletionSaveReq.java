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
public class MfgCompletionSaveReq {

    @NotNull(message = "生产订单不能为空")
    private Long orderId;

    @NotNull(message = "入库仓不能为空")
    private Long warehouseId;

    private LocalDate completionDate;

    @NotNull(message = "完工数量不能为空")
    @DecimalMin(value = "0.0001", message = "完工数量必须大于 0")
    private BigDecimal qty;

    private String remark;

    private Map<String, Object> ext;
}
