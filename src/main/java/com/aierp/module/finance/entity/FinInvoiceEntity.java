package com.aierp.module.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("fin_invoice")
public class FinInvoiceEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String docNo;
    private String invoiceType;
    private String invoiceNo;
    private LocalDate invoiceDate;
    private Long partnerId;
    private BigDecimal netAmount;
    private BigDecimal taxRate;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;
    private String sourceType;
    private Long sourceDocId;
    private String status;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
