package com.aierp.module.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("fin_voucher")
public class FinVoucherEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String docNo;
    private LocalDate voucherDate;
    private String period;
    private String status;
    private String sourceType;
    private String remark;
    private BigDecimal totalDebit;
    private BigDecimal totalCredit;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
