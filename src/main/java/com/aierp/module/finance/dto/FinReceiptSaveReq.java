package com.aierp.module.finance.dto;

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
public class FinReceiptSaveReq {

    @NotNull(message = "客户不能为空")
    private Long customerId;

    @NotNull(message = "收款金额不能为空")
    private BigDecimal amount;

    private LocalDate receivedDate;

    private String bank;

    private String remark;

    /** 核销明细：应收单 + 本次核销金额；为空表示仅登记收款不核销 */
    @Valid
    private List<Item> items;

    @Getter
    @Setter
    public static class Item {

        @NotNull(message = "应收单不能为空")
        private Long receivableId;

        @NotNull(message = "核销金额不能为空")
        private BigDecimal amount;
    }
}
