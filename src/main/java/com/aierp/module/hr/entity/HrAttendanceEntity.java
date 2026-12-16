package com.aierp.module.hr.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

/** 考勤记录（V29）：员工 + 期间唯一 */
@Getter
@Setter
@TableName("hr_attendance")
public class HrAttendanceEntity extends BaseEntity {

    private Long empId;
    /** YYYY-MM */
    private String period;
    private BigDecimal workDays;
    private BigDecimal actualDays;
    private Integer lateCount;
    private BigDecimal absentDays;
    private BigDecimal leaveDays;
    private BigDecimal overtimeHours;
    private String remark;
}
