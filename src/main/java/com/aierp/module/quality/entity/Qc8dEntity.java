package com.aierp.module.quality.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

/** 8D 报告台账（V29） */
@Getter
@Setter
@TableName("qc_8d")
public class Qc8dEntity extends BaseEntity {

    private String code;
    private String title;
    /** 客诉 / 来料 / 制程 / 售后 */
    private String source;
    private Long materialId;
    private String batchNo;
    /** low / medium / high */
    private String severity;
    /** d1..d8 / closed */
    private String status;
    private String owner;
    private LocalDate dueDate;
    private String content;
    private String remark;
}
