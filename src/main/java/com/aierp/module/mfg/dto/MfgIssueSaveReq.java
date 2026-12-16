package com.aierp.module.mfg.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class MfgIssueSaveReq {

    @NotNull(message = "生产订单不能为空")
    private Long orderId;

    /** issue 领料 / return 退料 */
    private String issueType;

    @NotNull(message = "仓库不能为空")
    private Long warehouseId;

    private LocalDate issueDate;

    private String remark;

    private Map<String, Object> ext;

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

        private String batchNo;

        private String remark;
    }
}
