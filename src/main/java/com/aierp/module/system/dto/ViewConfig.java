package com.aierp.module.system.dto;

import lombok.Data;

import java.util.List;

/**
 * 视图配置（服务端规范化后落库的 JSON 结构，version 预留前向兼容）。
 */
@Data
public class ViewConfig {

    private Integer version = 1;
    private List<ColumnPref> columns;
    /** comfortable | compact */
    private String density = "comfortable";
    private Integer pageSize = 10;
}
