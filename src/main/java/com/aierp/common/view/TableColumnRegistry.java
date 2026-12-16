package com.aierp.common.view;

import com.aierp.common.exception.BizException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 表格列注册表（用户视角 P0）：各模块列表的列字典。
 * - 新增列只改这里，前端「列设置」自动可选；
 * - 列可挂权限码（如成本/毛利），无权限用户不可见、不可保存、导出时同样过滤。
 */
@Component
public class TableColumnRegistry {

    private final Map<String, List<ColumnMeta>> tables = new LinkedHashMap<>();

    public TableColumnRegistry() {
        // 销售订单
        register("sale_order", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("orderDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("customerId", "客户", 180, true),
                ColumnMeta.text("warehouseId", "仓库", 140, false),
                new ColumnMeta("expectDate", "交货日期", ColumnMeta.TYPE_DATE, 110, "left", false, null),
                ColumnMeta.money("totalAmount", "金额", 130, true),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 采购订单
        register("purchase_order", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("orderDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("supplierId", "供应商", 180, true),
                ColumnMeta.text("warehouseId", "仓库", 140, false),
                new ColumnMeta("expectDate", "交货日期", ColumnMeta.TYPE_DATE, 110, "left", false, null),
                ColumnMeta.money("totalAmount", "金额", 130, true),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 库存调拨单
        register("inv_transfer", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("transferDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("fromWarehouseId", "调出仓", 140, true),
                ColumnMeta.text("toWarehouseId", "调入仓", 140, true),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 库存盘点单
        register("inv_stocktake", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("stocktakeDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("warehouseId", "仓库", 140, true),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 销售退货单
        register("sale_return", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("returnDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("customerId", "客户", 180, true),
                ColumnMeta.text("warehouseId", "仓库", 140, false),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 采购退货单
        register("purchase_return", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("returnDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("supplierId", "供应商", 180, true),
                ColumnMeta.text("warehouseId", "仓库", 140, false),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 生产 BOM
        register("mfg_bom", List.of(
                ColumnMeta.text("bomNo", "BOM 编号", 150, true),
                ColumnMeta.text("materialId", "成品", 180, true),
                ColumnMeta.text("version", "版本", 90, true),
                ColumnMeta.text("baseQty", "基准产出", 110, false),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 生产订单
        register("mfg_order", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                ColumnMeta.text("materialId", "产出成品", 180, true),
                ColumnMeta.text("planQty", "计划产量", 110, true),
                ColumnMeta.text("completedQty", "已完工", 110, true),
                ColumnMeta.text("warehouseId", "领料仓", 130, false),
                ColumnMeta.text("targetWarehouseId", "完工仓", 130, false),
                new ColumnMeta("planEndDate", "计划完工", ColumnMeta.TYPE_DATE, 120, "left", false, null),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 生产领退料
        register("mfg_issue", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("issueDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("orderId", "生产订单", 130, true),
                ColumnMeta.text("warehouseId", "仓库", 140, false),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null),
                ColumnMeta.text("remark", "备注", 200, false)
        ));
        // 完工入库
        register("mfg_completion", List.of(
                ColumnMeta.text("docNo", "单号", 150, true),
                new ColumnMeta("completionDate", "日期", ColumnMeta.TYPE_DATE, 110, "left", true, null),
                ColumnMeta.text("orderId", "生产订单", 130, true),
                ColumnMeta.text("qty", "完工数量", 110, true),
                ColumnMeta.money("amount", "成本金额", 130, false),
                new ColumnMeta("status", "状态", ColumnMeta.TYPE_STATUS, 130, "left", true, null)
        ));
    }

    protected final void register(String tableKey, List<ColumnMeta> columns) {
        tables.put(tableKey, List.copyOf(columns));
    }

    /** 未知表格 404（防呆：表编码来自路径参数） */
    public List<ColumnMeta> columnsOf(String tableKey) {
        List<ColumnMeta> cols = tableKey == null ? null : tables.get(tableKey);
        if (cols == null) {
            throw new BizException(404, "未知表格: " + tableKey + "，可用: " + tables.keySet());
        }
        return cols;
    }

    public Set<String> tableKeys() {
        return tables.keySet();
    }
}
