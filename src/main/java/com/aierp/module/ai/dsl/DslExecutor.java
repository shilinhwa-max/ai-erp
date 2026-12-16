package com.aierp.module.ai.dsl;

import com.aierp.common.exception.BizException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DSL 执行器：白名单 SQL 片段映射 + 全参数化。
 * 列名只来自本类常量映射，用户输入一律作为绑定参数，杜绝 SQL 注入。
 * 数据域：purchase/sales/delivery 按 create_by 过滤（scope 2 本部门 / 3 本人）。
 */
@Component
public class DslExecutor {

    private final JdbcTemplate jdbc;

    public DslExecutor(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public QueryResult execute(QueryPlan plan, DataScope scope) {
        String source = plan.getSource();
        String fromClause;
        Map<String, String> metricExpr = new LinkedHashMap<>();
        Map<String, String> dimExpr = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder();
        List<Object> args = new ArrayList<>();
        String dateColumn = null;

        switch (source) {
            case "purchase" -> {
                fromClause = "FROM pur_order o "
                        + "JOIN pur_order_item i ON i.order_id = o.id AND i.is_deleted = 0 "
                        + "JOIN base_material m ON m.id = i.material_id "
                        + "LEFT JOIN base_supplier s ON s.id = o.supplier_id "
                        + "LEFT JOIN base_category cat ON cat.id = m.category_id ";
                where.append("WHERE o.is_deleted = 0 ");
                metricExpr.put("order_amount", "SUM(i.price * i.qty)");
                metricExpr.put("order_qty", "SUM(i.qty)");
                metricExpr.put("unsettled_qty", "SUM(i.qty - i.qty_received)");
                dimExpr.put("supplier", "s.name");
                dimExpr.put("material", "m.name");
                dimExpr.put("warehouse", "CAST(o.warehouse_id AS CHAR)");
                dimExpr.put("category", "cat.name");
                dimExpr.put("month", "DATE_FORMAT(o.order_date, '%Y-%m')");
                dimExpr.put("status", "o.status");
                eqFilter(plan, where, args, "status", "o.status");
                eqFilterLong(plan, where, args, "supplierId", "o.supplier_id");
                eqFilterLong(plan, where, args, "materialId", "i.material_id");
                eqFilterLong(plan, where, args, "warehouseId", "o.warehouse_id");
                dataScope(where, args, "o.create_by", scope);
                dateColumn = "o.order_date";
            }
            case "sales" -> {
                fromClause = "FROM sal_order o "
                        + "JOIN sal_order_item i ON i.order_id = o.id AND i.is_deleted = 0 "
                        + "JOIN base_material m ON m.id = i.material_id "
                        + "LEFT JOIN base_customer c ON c.id = o.customer_id "
                        + "LEFT JOIN base_category cat ON cat.id = m.category_id ";
                where.append("WHERE o.is_deleted = 0 ");
                metricExpr.put("order_amount", "SUM(i.price * i.qty)");
                metricExpr.put("order_qty", "SUM(i.qty)");
                metricExpr.put("unsettled_qty", "SUM(i.qty - i.qty_delivered)");
                dimExpr.put("customer", "c.name");
                dimExpr.put("material", "m.name");
                dimExpr.put("warehouse", "CAST(o.warehouse_id AS CHAR)");
                dimExpr.put("category", "cat.name");
                dimExpr.put("month", "DATE_FORMAT(o.order_date, '%Y-%m')");
                dimExpr.put("status", "o.status");
                eqFilter(plan, where, args, "status", "o.status");
                eqFilterLong(plan, where, args, "customerId", "o.customer_id");
                eqFilterLong(plan, where, args, "materialId", "i.material_id");
                eqFilterLong(plan, where, args, "warehouseId", "o.warehouse_id");
                dataScope(where, args, "o.create_by", scope);
                dateColumn = "o.order_date";
            }
            case "delivery" -> {
                fromClause = "FROM sal_delivery d "
                        + "JOIN sal_delivery_item i ON i.delivery_id = d.id AND i.is_deleted = 0 "
                        + "JOIN base_material m ON m.id = i.material_id "
                        + "LEFT JOIN base_customer c ON c.id = d.customer_id ";
                where.append("WHERE d.is_deleted = 0 AND d.status = 'posted' ");
                metricExpr.put("sales_amount", "SUM(i.price * i.qty)");
                metricExpr.put("cost_amount", "SUM(i.total_cost)");
                metricExpr.put("gross_profit", "SUM(i.price * i.qty) - SUM(i.total_cost)");
                metricExpr.put("order_qty", "SUM(i.qty)");
                dimExpr.put("customer", "c.name");
                dimExpr.put("material", "m.name");
                dimExpr.put("warehouse", "CAST(d.warehouse_id AS CHAR)");
                dimExpr.put("month", "DATE_FORMAT(d.delivery_date, '%Y-%m')");
                eqFilterLong(plan, where, args, "customerId", "d.customer_id");
                eqFilterLong(plan, where, args, "materialId", "i.material_id");
                eqFilterLong(plan, where, args, "warehouseId", "d.warehouse_id");
                dataScope(where, args, "d.create_by", scope);
                dateColumn = "d.delivery_date";
            }
            case "stock" -> {
                fromClause = "FROM inv_stock k "
                        + "JOIN base_material m ON m.id = k.material_id "
                        + "LEFT JOIN base_category cat ON cat.id = m.category_id ";
                where.append("WHERE 1 = 1 ");
                metricExpr.put("stock_qty", "SUM(k.qty)");
                metricExpr.put("safety_stock", "SUM(m.safety_stock)");
                dimExpr.put("material", "m.name");
                dimExpr.put("warehouse", "CAST(k.warehouse_id AS CHAR)");
                dimExpr.put("category", "cat.name");
                eqFilterLong(plan, where, args, "materialId", "k.material_id");
                eqFilterLong(plan, where, args, "warehouseId", "k.warehouse_id");
            }
            default -> throw new BizException(400, "未知 source: " + source);
        }

        dateRangeFilter(plan, where, args, dateColumn);

        List<String> dims = plan.getDimensions() == null ? List.of() : plan.getDimensions();
        List<String> selectedDims = new ArrayList<>();
        for (String d : dims) {
            String expr = dimExpr.get(d);
            if (expr == null) {
                throw new BizException(400, "维度 [" + d + "] 无可用表达式");
            }
            selectedDims.add(expr + " AS " + d);
        }

        List<String> selectedMetrics = new ArrayList<>();
        for (String m : plan.getMetrics()) {
            String expr = metricExpr.get(m);
            if (expr == null) {
                throw new BizException(400, "指标 [" + m + "] 无可用表达式");
            }
            selectedMetrics.add(expr + " AS " + m);
        }

        StringBuilder sql = new StringBuilder("SELECT ");
        if (!selectedDims.isEmpty()) {
            sql.append(String.join(", ", selectedDims)).append(", ");
        }
        sql.append(String.join(", ", selectedMetrics)).append(' ').append(fromClause).append(where);

        if (!dims.isEmpty()) {
            sql.append("GROUP BY ").append(String.join(", ", dims)).append(' ');
        }
        if (plan.getOrderBy() != null && plan.getOrderBy().getMetric() != null) {
            String orderExpr = metricExpr.get(plan.getOrderBy().getMetric());
            boolean desc = Boolean.TRUE.equals(plan.getOrderBy().getDesc());
            sql.append("ORDER BY ").append(orderExpr).append(desc ? " DESC" : " ASC").append(' ');
        }
        sql.append("LIMIT ?");
        args.add(plan.getLimit());

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), args.toArray());
        for (Map<String, Object> row : rows) {
            normalize(row);
        }

        List<String> columns = new ArrayList<>(dims);
        columns.addAll(plan.getMetrics());

        QueryResult result = new QueryResult();
        result.setColumns(columns);
        result.setRows(rows);
        result.setRowCount(rows.size());
        result.setCalc(buildCalc(plan));
        result.setSources(List.of(
                new QueryResult.SourceRef(sourceTable(source), rows.size(), LocalDateTime.now())));
        return result;
    }

    private void eqFilter(QueryPlan plan, StringBuilder where, List<Object> args, String key, String column) {
        if (plan.getFilters() == null) return;
        Object v = plan.getFilters().get(key);
        if (v == null || v.toString().isBlank()) return;
        where.append("AND ").append(column).append(" = ? ");
        args.add(v.toString());
    }

    private void eqFilterLong(QueryPlan plan, StringBuilder where, List<Object> args, String key, String column) {
        if (plan.getFilters() == null) return;
        Object v = plan.getFilters().get(key);
        if (v == null || v.toString().isBlank()) return;
        try {
            where.append("AND ").append(column).append(" = ? ");
            args.add(Long.parseLong(v.toString()));
        } catch (NumberFormatException e) {
            throw new BizException(400, "过滤键 [" + key + "] 应为数字: " + v);
        }
    }

    private void dateRangeFilter(QueryPlan plan, StringBuilder where, List<Object> args, String dateColumn) {
        if (dateColumn == null || plan.getFilters() == null) return;
        Object range = plan.getFilters().get("dateRange");
        if (!(range instanceof Map<?, ?> r)) return;
        Object from = r.get("from");
        if (from != null && !from.toString().isBlank()) {
            where.append("AND ").append(dateColumn).append(" >= ? ");
            args.add(parseDate(from.toString()));
        }
        Object to = r.get("to");
        if (to != null && !to.toString().isBlank()) {
            where.append("AND ").append(dateColumn).append(" <= ? ");
            args.add(parseDate(to.toString()));
        }
    }

    private LocalDate parseDate(String s) {
        try {
            return LocalDate.parse(s);
        } catch (Exception e) {
            throw new BizException(400, "日期格式应为 yyyy-MM-dd: " + s);
        }
    }

    private void dataScope(StringBuilder where, List<Object> args, String createByColumn, DataScope scope) {
        if (scope == null) return;
        if (scope.scope() == 3) {
            where.append("AND ").append(createByColumn).append(" = ? ");
            args.add(scope.userId());
        } else if (scope.scope() == 2 && scope.deptId() != null) {
            where.append("AND ").append(createByColumn)
                 .append(" IN (SELECT id FROM sys_user WHERE dept_id = ?) ");
            args.add(scope.deptId());
        }
    }

    private void normalize(Map<String, Object> row) {
        for (Map.Entry<String, Object> e : row.entrySet()) {
            if (e.getValue() instanceof BigDecimal bd) {
                e.setValue(bd.stripTrailingZeros().toPlainString());
            }
        }
    }

    private String sourceTable(String source) {
        return switch (source) {
            case "purchase" -> "pur_order+pur_order_item";
            case "sales" -> "sal_order+sal_order_item";
            case "delivery" -> "sal_delivery+sal_delivery_item";
            case "stock" -> "inv_stock";
            default -> source;
        };
    }

    private String buildCalc(QueryPlan plan) {
        return "source=" + plan.getSource()
                + " metrics=" + plan.getMetrics()
                + (plan.getDimensions() == null || plan.getDimensions().isEmpty() ? "" : " dims=" + plan.getDimensions())
                + (plan.getFilters() == null ? "" : " filters=" + plan.getFilters())
                + " limit=" + plan.getLimit();
    }

    public record DataScope(int scope, Long userId, Long deptId) {
    }
}
