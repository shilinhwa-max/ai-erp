package com.aierp.module.mfg.entity;

import com.aierp.common.base.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/** 工艺路线（V29）：stepsJson 存工序步骤 */
@Getter
@Setter
@TableName("mfg_routing")
public class MfgRoutingEntity extends BaseEntity {

    private String code;
    private String name;
    private Long materialId;
    private String version;
    private String stepsJson;
    private Integer status;
    private String remark;
}
