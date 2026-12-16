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
public class PurReceiptSaveReq {

    @NotNull(message = "采购订单不能为空")
    private Long orderId;

    private LocalDate receiptDate;

    private String remark;

    @NotEmpty(message = "明细不能为空")
    @Valid
    private List<Item> items;

    @Getter
    @Setter
    public static class Item {

        @NotNull(message = "订单行不能为空")
        private Long orderItemId;

        @NotNull(message = "数量不能为空")
        private BigDecimal qty;

        private BigDecimal price;
    }
}
