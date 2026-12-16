package com.aierp.module.ai.dsl;

import com.aierp.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * DSL 白名单校验（docs/05 §3）。校验失败抛 400，AI 自动重试一次修正。
 */
@Component
public class DslValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static final Set<String> METRICS = Set.of(
            "order_amount", "order_qty", "unsettled_qty",
            "stock_qty", "safety_stock",
            "sales_amount", "cost_amount", "gross_profit");

    public static final Set<String> SOURCES = Set.of("purchase", "sales", "delivery", "stock");

    /** 各数据源允许的指标（防止跨源混查） */
    public static final Map<String, Set<String>> SOURCE_METRICS = Map.of(
            "purchase", Set.of("order_amount", "order_qty", "unsettled_qty"),
            "sales", Set.of("order_amount", "order_qty", "unsettled_qty"),
            "delivery", Set.of("sales_amount", "cost_amount", "gross_profit", "order_qty"),
            "stock", Set.of("stock_qty", "safety_stock"));

    public static final Set<String> DIMENSIONS = Set.of(
            "customer", "supplier", "material", "warehouse", "category", "month", "status");

    /** 各数据源允许的维度 */
    public static final Map<String, Set<String>> SOURCE_DIMENSIONS = Map.of(
            "purchase", Set.of("supplier", "material", "warehouse", "category", "month", "status"),
            "sales", Set.of("customer", "material", "warehouse", "category", "month", "status"),
            "delivery", Set.of("customer", "material", "warehouse", "month"),
            "stock", Set.of("material", "warehouse", "category"));

    public static final Set<String> FILTER_KEYS = Set.of(
            "status", "dateRange", "customerId", "supplierId", "materialId", "warehouseId");

    public static final int MAX_LIMIT = 10000;
    public static final int DEFAULT_LIMIT = 1000;

    public QueryPlan validateAndParse(String dslJson) {
        QueryPlan plan;
        try {
            plan = MAPPER.readValue(dslJson, QueryPlan.class);
        } catch (Exception e) {
            throw new BizException(400, "DSL 不是合法 JSON: " + e.getMessage());
        }
        if (plan.getSource() == null || !SOURCES.contains(plan.getSource())) {
            throw new BizException(400, "source 必须为 " + SOURCES + " 之一");
        }
        Set<String> allowedMetrics = SOURCE_METRICS.get(plan.getSource());
        if (plan.getMetrics() == null || plan.getMetrics().isEmpty()) {
            throw new BizException(400, "metrics 不能为空");
        }
        for (String m : plan.getMetrics()) {
            if (!METRICS.contains(m)) {
                throw new BizException(400, "未知指标 [" + m + "]，可用: " + METRICS);
            }
            if (!allowedMetrics.contains(m)) {
                throw new BizException(400, "指标 [" + m + "] 不适用于 source=" + plan.getSource()
                        + "，该源可用: " + allowedMetrics);
            }
        }
        if (plan.getDimensions() != null) {
            Set<String> allowedDims = SOURCE_DIMENSIONS.get(plan.getSource());
            for (String d : plan.getDimensions()) {
                if (!DIMENSIONS.contains(d)) {
                    throw new BizException(400, "未知维度 [" + d + "]，可用: " + DIMENSIONS);
                }
                if (!allowedDims.contains(d)) {
                    throw new BizException(400, "维度 [" + d + "] 不适用于 source=" + plan.getSource()
                            + "，该源可用: " + allowedDims);
                }
            }
        }
        if (plan.getFilters() != null) {
            for (String k : plan.getFilters().keySet()) {
                if (!FILTER_KEYS.contains(k)) {
                    throw new BizException(400, "未知过滤键 [" + k + "]，可用: " + FILTER_KEYS);
                }
            }
        }
        if (plan.getOrderBy() != null && plan.getOrderBy().getMetric() != null
                && !METRICS.contains(plan.getOrderBy().getMetric())) {
            throw new BizException(400, "orderBy 指标 [" + plan.getOrderBy().getMetric() + "] 不在白名单");
        }
        if (plan.getLimit() == null || plan.getLimit() <= 0) {
            plan.setLimit(DEFAULT_LIMIT);
        }
        if (plan.getLimit() > MAX_LIMIT) {
            throw new BizException(400, "limit 超过上限 " + MAX_LIMIT);
        }
        return plan;
    }
}
