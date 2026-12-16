package com.aierp.module.system.dto;

import lombok.Data;

import java.util.List;

/** 导航排版请求：分组/模块排序 + 隐藏集合 */
@Data
public class NavOrderReq {

    /** 分组顺序（group_code 列表，按顺序写 sort_no） */
    private List<String> groups;

    /** 模块顺序（module_code 列表，按顺序写 sort_no；可跨分组） */
    private List<String> modules;

    /** 隐藏的模块编码 */
    private List<String> hidden;

    /** 自动排版策略：live（已上线优先）| name（按名称）| kind（按类型）| reset（恢复默认） */
    private String strategy;
}
