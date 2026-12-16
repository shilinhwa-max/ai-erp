package com.aierp.module.finance.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 记账凭证保存请求（借贷必须平衡） */
@Data
public class VoucherSaveReq {

    @NotNull(message = "凭证日期不能为空")
    private LocalDate voucherDate;

    @Size(max = 255)
    private String remark;

    @NotEmpty(message = "分录不能为空")
    @Valid
    private List<Entry> entries;

    @Data
    public static class Entry {

        @NotNull(message = "科目不能为空")
        private Long accountId;

        @Size(max = 200)
        private String summary;

        private BigDecimal debit;
        private BigDecimal credit;
    }
}
