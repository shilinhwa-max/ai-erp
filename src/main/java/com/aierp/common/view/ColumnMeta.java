package com.aierp.common.view;

/**
 * 表格列元数据（服务端列注册表条目）。
 * 前端「列设置」只能从注册表选择列，防止越权展示与渲染异常；
 * permission 非空时，仅对该权限持有者下发该列（含后续导出）。
 */
public record ColumnMeta(
        String key,
        String label,
        String type,
        int width,
        String align,
        boolean visibleByDefault,
        String permission) {

    public static final String TYPE_TEXT = "text";
    public static final String TYPE_DATE = "date";
    public static final String TYPE_MONEY = "money";
    public static final String TYPE_STATUS = "status";
    public static final String TYPE_NUMBER = "number";

    public static ColumnMeta text(String key, String label, int width, boolean visibleByDefault) {
        return new ColumnMeta(key, label, TYPE_TEXT, width, "left", visibleByDefault, null);
    }

    public static ColumnMeta money(String key, String label, int width, boolean visibleByDefault) {
        return new ColumnMeta(key, label, TYPE_MONEY, width, "right", visibleByDefault, null);
    }
}
