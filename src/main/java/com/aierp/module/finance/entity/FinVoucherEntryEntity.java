package com.aierp.module.finance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("fin_voucher_entry")
public class FinVoucherEntryEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long voucherId;
    private Integer lineNo;
    private Long accountId;
    private String summary;
    private BigDecimal debit;
    private BigDecimal credit;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    private Integer isDeleted;
}
