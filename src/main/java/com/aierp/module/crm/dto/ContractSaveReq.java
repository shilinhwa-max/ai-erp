package com.aierp.module.crm.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

@Getter
@Setter
public class ContractSaveReq {

    @NotNull(message = "客户不能为空")
    private Long customerId;

    private Long oppId;

    @NotBlank(message = "合同名称不能为空")
    @Size(max = 128, message = "合同名称过长")
    private String name;

    private LocalDate signDate;
    private LocalDate startDate;
    private LocalDate endDate;

    @DecimalMin(value = "0", message = "合同金额不能为负")
    private BigDecimal amount;

    @DecimalMin(value = "0", message = "税率不能为负")
    private BigDecimal taxRate;

    private String remark;
    private Map<String, Object> ext;
}
