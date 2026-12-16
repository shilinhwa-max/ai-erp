package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 计件工资（V30） */
@Getter
@Setter
@TableName("hr_piece_rate")
public class HrPieceRateEntity extends BaseEntity {

    private Long empId;
    private String period;
    private String processName;
    private BigDecimal qty;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    private String status;
    private String remark;
}
