package com.aierp.module.ai.dsl;

import com.aierp.common.exception.BizException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DSL 白名单校验 —— AI 安全边界的核心防线（R-07 / 流程文件 §4 步骤 1.6）
 */
class DslValidatorTest {

    private final DslValidator validator = new DslValidator();

    private BizException reject(String json) {
        return assertThrows(BizException.class, () -> validator.validateAndParse(json));
    }

    @Test
    @DisplayName("合法计划应通过并套用默认 limit")
    void validPlanAccepted() {
        QueryPlan p = validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],\"dimensions\":[\"customer\"]}");
        assertEquals("delivery", p.getSource());
        assertEquals(DslValidator.DEFAULT_LIMIT, p.getLimit());
    }

    // ---------- SQL 注入面 ----------

    @ParameterizedTest(name = "非法 source 被拒：{0}")
    @ValueSource(strings = {
            "(SELECT 1)",
            "sal_order; DROP TABLE sal_order",
            "delivery UNION SELECT password_hash FROM sys_user",
            "information_schema.tables",
            ""
    })
    @DisplayName("未授权数据源必须拒绝")
    void illegalSourceRejected(String source) {
        assertEquals(400, reject("{\"source\":\"" + source.replace("\"", "\\\"")
                + "\",\"metrics\":[\"sales_amount\"]}").getCode());
    }

    @ParameterizedTest(name = "非法 metric 被拒：{0}")
    @ValueSource(strings = {
            "sales_amount; DROP TABLE sal_order",
            "password_hash",
            "(SELECT GROUP_CONCAT(password_hash) FROM sys_user)",
            "unknown_metric"
    })
    @DisplayName("未授权指标必须拒绝")
    void illegalMetricRejected(String metric) {
        assertEquals(400, reject(
                "{\"source\":\"delivery\",\"metrics\":[\"" + metric + "\"]}").getCode());
    }

    @Test
    @DisplayName("指标与数据源不匹配必须拒绝（防跨源混查）")
    void metricNotAllowedForSource() {
        // gross_profit 只在 delivery 源可用
        assertEquals(400, reject("{\"source\":\"stock\",\"metrics\":[\"gross_profit\"]}").getCode());
        assertEquals(400, reject("{\"source\":\"purchase\",\"metrics\":[\"sales_amount\"]}").getCode());
    }

    @ParameterizedTest(name = "非法维度被拒：{0}")
    @ValueSource(strings = {"id", "password_hash", "c.name", "1", "unknown_dim"})
    @DisplayName("未授权维度必须拒绝")
    void illegalDimensionRejected(String dim) {
        assertEquals(400, reject(
                "{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],\"dimensions\":[\"" + dim + "\"]}").getCode());
    }

    @Test
    @DisplayName("非法过滤键必须拒绝")
    void illegalFilterKeyRejected() {
        assertEquals(400, reject("{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],"
                + "\"filters\":{\"1=1 OR 1=1\":\"x\"}}").getCode());
        assertEquals(400, reject("{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],"
                + "\"filters\":{\"password\":\"x\"}}").getCode());
    }

    @Test
    @DisplayName("orderBy 指标必须在白名单内")
    void illegalOrderByRejected() {
        assertEquals(400, reject("{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],"
                + "\"orderBy\":{\"metric\":\"password_hash\",\"desc\":true}}").getCode());
    }

    @Test
    @DisplayName("limit 超过上限必须拒绝")
    void limitCapEnforced() {
        BizException e = reject("{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],"
                + "\"limit\":" + (DslValidator.MAX_LIMIT + 1) + "}");
        assertTrue(e.getMessage().contains(String.valueOf(DslValidator.MAX_LIMIT)));
    }

    @Test
    @DisplayName("limit <=0 或缺省时套用默认值")
    void limitDefaultApplied() {
        assertEquals(DslValidator.DEFAULT_LIMIT, validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],\"limit\":0}").getLimit());
        assertEquals(DslValidator.DEFAULT_LIMIT, validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],\"limit\":-5}").getLimit());
    }

    @Test
    @DisplayName("非 JSON 与缺字段必须拒绝")
    void malformedInputRejected() {
        assertEquals(400, reject("not json at all").getCode());
        assertEquals(400, reject("{}").getCode());
        assertEquals(400, reject("{\"source\":\"delivery\"}").getCode());
        assertEquals(400, reject("{\"source\":\"delivery\",\"metrics\":[]}").getCode());
    }
}