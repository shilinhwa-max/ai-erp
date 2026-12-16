package com.aierp.module.system.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CustomFieldCreateReq {

    private String label;
    private String fieldType;
    private List<String> options;
    private Boolean required;
    private String defaultValue;
}
