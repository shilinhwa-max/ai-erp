package com.aierp.module.mfg.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class BomSaveReq {

    @NotNull(message = "成品物料不能为空")
    private Long materialId;

    private String version;

    @DecimalMin(value = "0.0001", message = "基准产出数量必须大于 0")
    private BigDecimal baseQty;

    private String remark;

    private Map<String, Object> ext;

    @NotEmpty(message = "BOM 子件不能为空")
    @Valid
    private List<Item> items;

    @Getter
    @Setter
    public static class Item {

        @NotNull(message = "子件物料不能为空")
        private Long componentId;

        @NotNull(message = "单位用量不能为空")
        @DecimalMin(value = "0.000001", message = "单位用量必须大于 0")
        private BigDecimal qtyPer;

        @DecimalMin(value = "0", message = "损耗率不能为负")
        private BigDecimal lossRate;

        private String remark;
    }
}
