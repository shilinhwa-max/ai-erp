package com.aierp.module.system.dto;

import lombok.Data;

import java.util.Map;

/** 通用台账记录请求 */
@Data
public class ModuleRecordReq {

    private String title;

    /** open/doing/done/closed */
    private String status;

    private Map<String, Object> data;

    private String remark;
}
