package com.aierp.module.finance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 发票台账保存请求（不含税金额 + 税率 → 服务端计算税额与价税合计） */
@Data
public class InvoiceSaveReq {

    @NotBlank(message = "发票类型不能为空")
    private String invoiceType;

    @Size(max = 64)
    private String invoiceNo;

    @NotNull(message = "开票日期不能为空")
    private LocalDate invoiceDate;

    @NotNull(message = "往来单位不能为空")
    private Long partnerId;

    @NotNull(message = "不含税金额不能为空")
    @DecimalMin(value = "0.01", message = "不含税金额必须大于 0")
    private BigDecimal netAmount;

    private BigDecimal taxRate;

    @Size(max = 255)
    private String remark;
}
