package com.aierp.module.hr.dto;

import jakarta.validation.constraints.DecimalMin;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
public class PayrollSaveReq {

    @DecimalMin(value = "0", message = "绩效奖金不能为负")
    private BigDecimal bonus;

    @DecimalMin(value = "0", message = "扣款不能为负")
    private BigDecimal deduction;

    @DecimalMin(value = "0", message = "社保公积金不能为负")
    private BigDecimal socialInsurance;

    private String remark;
}
