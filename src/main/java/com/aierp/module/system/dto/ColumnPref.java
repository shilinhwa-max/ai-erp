package com.aierp.module.system.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单列偏好：key 必须存在于对应表格的列注册表；数组顺序即列顺序。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ColumnPref {

    private String key;
    private Boolean visible;
    private Integer width;
    private Boolean pinned;
}
