package com.aierp.module.system.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CustomFieldUpdateReq {

    private String label;
    /** 仅允许与现有类型相同（类型不可变） */
    private String fieldType;
    private List<String> options;
    private Boolean required;
    private String defaultValue;
    private Integer sortNo;
    private Boolean enabled;
}
