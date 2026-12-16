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
public class OpportunitySaveReq {

    @NotNull(message = "客户不能为空")
    private Long customerId;

    @NotBlank(message = "商机名称不能为空")
    @Size(max = 128, message = "商机名称过长")
    private String name;

    @DecimalMin(value = "0", message = "预计金额不能为负")
    private BigDecimal estAmount;

    private Integer winRate;
    private Long ownerId;
    private LocalDate expectedCloseDate;
    private String source;
    private String remark;
    private Map<String, Object> ext;
}
