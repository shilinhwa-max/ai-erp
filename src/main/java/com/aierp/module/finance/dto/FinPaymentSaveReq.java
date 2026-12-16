package com.aierp.module.finance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
public class FinPaymentSaveReq {

    @NotNull(message = "供应商不能为空")
    private Long supplierId;

    @NotNull(message = "付款金额不能为空")
    private BigDecimal amount;

    private LocalDate paidDate;

    private String bank;

    private String remark;

    @Valid
    private List<Item> items;

    @Getter
    @Setter
    public static class Item {

        @NotNull(message = "应付单不能为空")
        private Long payableId;

        @NotNull(message = "核销金额不能为空")
        private BigDecimal amount;
    }
}
