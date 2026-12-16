package com.aierp.module.ai.dsl;

import com.aierp.common.exception.BizException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * C02：DSL 在真实 MySQL（ONLY_FULL_GROUP_BY）下的集成测试（流程文件 §4 步骤 1.6）。
 *
 * 环境：
 * - 连接参数取自 MYSQL_HOST/MYSQL_PORT/MYSQL_USER/MYSQL_PASSWORD 环境变量（与 CI 一致）；
 * - 目标库优先取 AIERP_TEST_DB，其次 MYSQL_DB（CI 为 aierp_test），本地默认 aierp_dsl_it；
 * - 拒绝在主库 aierp 上运行破坏性用例（需显式 AIERP_TEST_DB 才放行）；
 * - MySQL 不可达时整体跳过（assume），不阻塞纯单元测试场景。
 *
 * 覆盖：全部 source×metric×dim 白名单组合的真实执行、多维聚合数值、数据域过滤、
 * 日期范围、行数上限、结果证据字段（calc/sources）。
 */
class DslMySqlIntegrationTest {

    private static final String HOST = envOr("MYSQL_HOST", "127.0.0.1");
    private static final String PORT = envOr("MYSQL_PORT", "3306");
    private static final String USER = envOr("MYSQL_USER", "aierp");
    private static final String PASS = envOr("MYSQL_PASSWORD", "aierp123456");
    private static final String DB = firstNonBlank(
            System.getenv("AIERP_TEST_DB"), System.getenv("MYSQL_DB"), "aierp_dsl_it");

    private static final String URL = "jdbc:mysql://" + HOST + ":" + PORT + "/" + DB
            + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai"
            + "&useSSL=false&allowPublicKeyRetrieval=true&connectTimeout=3000&socketTimeout=10000";

    private static DataSource dataSource;
    private static JdbcTemplate jdbc;
    private static DslExecutor executor;
    private static DslValidator validator;
    private static boolean available;

    private static String envOr(String key, String def) {
        String v = System.getenv(key);
        return v == null || v.isBlank() ? def : v;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    @BeforeAll
    static void setUp() {
        String explicitDb = System.getenv("AIERP_TEST_DB");
        Assumptions.assumeTrue(explicitDb != null || !"aierp".equals(DB),
                "拒绝在主库 aierp 上执行破坏性集成测试（请设置 AIERP_TEST_DB）");

        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            available = true;
        } catch (Exception e) {
            available = false;
            Assumptions.assumeTrue(false, "MySQL 不可达，跳过 DSL 集成测试: " + e.getMessage());
        }

        org.flywaydb.core.Flyway flyway = org.flywaydb.core.Flyway.configure()
                .dataSource(URL, USER, PASS)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .load();
        flyway.migrate();

        org.apache.ibatis.datasource.pooled.PooledDataSource ds =
                new org.apache.ibatis.datasource.pooled.PooledDataSource(
                        "com.mysql.cj.jdbc.Driver", URL, USER, PASS);
        dataSource = ds;
        jdbc = new JdbcTemplate(ds);
        executor = new DslExecutor(jdbc);
        validator = new DslValidator();

        seedFixtures();
    }

    @AfterAll
    static void tearDown() {
        if (dataSource instanceof org.apache.ibatis.datasource.pooled.PooledDataSource ds) {
            ds.forceCloseAll();
        }
    }

    /** 确定性夹具：全部显式 ID，先清后插，可重复执行。 */
    private static void seedFixtures() {
        String[] tables = {"sal_delivery_item", "sal_delivery", "sal_order_item", "sal_order",
                "pur_order_item", "pur_order", "inv_stock", "base_material", "base_supplier",
                "base_customer", "base_category", "sys_user"};
        for (String t : tables) {
            jdbc.execute("DELETE FROM " + t);
        }

        jdbc.update("INSERT INTO sys_user(id, username, password_hash, real_name, dept_id) VALUES "
                + "(1,'dsl_u1','x','用户一',10),(2,'dsl_u2','x','用户二',20)");
        jdbc.update("INSERT INTO base_category(id, code, name, type) VALUES (1,'CAT-M','机械件',1)");
        jdbc.update("INSERT INTO base_material(id, code, name, category_id, safety_stock, price, cost_price) VALUES "
                + "(101,'M-STEEL','钢材',1,50,0,0),(102,'M-CHIP','芯片',1,100,0,0)");
        jdbc.update("INSERT INTO base_supplier(id, code, name) VALUES (201,'SUP-ALPHA','阿尔法供应商')");
        jdbc.update("INSERT INTO base_customer(id, code, name) VALUES (301,'CUS-BETA','贝塔客户')");

        // 采购：401 已审批（100×10=1000，已收 40 → 未清 60）；402 草稿（50×20=1000）
        jdbc.update("INSERT INTO pur_order(id, doc_no, supplier_id, warehouse_id, order_date, status, create_by) VALUES "
                + "(401,'PO-IT-0001',201,1,'2026-09-10','approved',1),"
                + "(402,'PO-IT-0002',201,1,'2026-09-11','draft',2)");
        jdbc.update("INSERT INTO pur_order_item(order_id, line_no, material_id, qty, price, amount, qty_received) VALUES "
                + "(401,1,101,100,10,1000,40),(402,1,102,50,20,1000,0)");

        // 销售：501（30×50=1500，已发 10 → 未清 20）；502（10×80=800）
        jdbc.update("INSERT INTO sal_order(id, doc_no, customer_id, warehouse_id, order_date, status, create_by) VALUES "
                + "(501,'SO-IT-0001',301,1,'2026-09-15','approved',1),"
                + "(502,'SO-IT-0002',301,1,'2026-09-16','approved',2)");
        jdbc.update("INSERT INTO sal_order_item(order_id, line_no, material_id, qty, price, amount, qty_delivered) VALUES "
                + "(501,1,101,30,50,1500,10),(502,1,102,10,80,800,0)");

        // 出库：601 posted（售价 500 / 成本 300 → 毛利 200）；602 draft 不计入
        jdbc.update("INSERT INTO sal_delivery(id, doc_no, order_id, customer_id, warehouse_id, delivery_date, status, create_by) VALUES "
                + "(601,'SD-IT-0001',501,301,1,'2026-09-20','posted',1),"
                + "(602,'SD-IT-0002',501,301,1,'2026-09-21','draft',1)");
        jdbc.update("INSERT INTO sal_delivery_item(delivery_id, order_item_id, material_id, qty, price, unit_cost, total_cost) VALUES "
                + "(601,1,101,10,50,30,300),(602,2,101,5,50,30,150)");

        jdbc.update("INSERT INTO inv_stock(warehouse_id, material_id, qty, avg_cost) VALUES "
                + "(1,101,25,4),(1,102,80,2.5)");
    }

    /** 全部白名单组合（source × metric × dim 单维） */
    static Stream<String> whitelistCombos() {
        List<String> combos = new ArrayList<>();
        for (String source : List.of("purchase", "sales", "delivery", "stock")) {
            for (String metric : sorted(DslValidator.SOURCE_METRICS.get(source))) {
                for (String dim : sorted(DslValidator.SOURCE_DIMENSIONS.get(source))) {
                    combos.add(source + "|" + metric + "|" + dim);
                }
            }
        }
        return combos.stream();
    }

    private static Set<String> sorted(Set<String> in) {
        return new LinkedHashSet<>(in.stream().sorted().toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("whitelistCombos")
    @DisplayName("C02：每个白名单 source×metric×dim 组合在 MySQL 真实执行通过")
    void everyWhitelistComboExecutes(String combo) {
        String[] parts = combo.split("\\|");
        String dsl = "{\"source\":\"" + parts[0] + "\",\"metrics\":[\"" + parts[1]
                + "\"],\"dimensions\":[\"" + parts[2] + "\"],\"limit\":100}";
        QueryPlan plan = validator.validateAndParse(dsl);
        QueryResult result = executor.execute(plan, new DslExecutor.DataScope(1, null, null));
        assertNotNull(result);
        assertNotNull(result.getColumns());
        assertTrue(result.getColumns().contains(parts[1]));
        assertNotNull(result.getCalc());
        assertFalse(result.getSources().isEmpty());
    }

    @Test
    @DisplayName("C02：delivery 三指标 × customer,month 多维聚合数值正确（ONLY_FULL_GROUP_BY）")
    void multiMetricMultiDimAggregation() {
        QueryPlan plan = validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"sales_amount\",\"cost_amount\",\"gross_profit\"],"
                        + "\"dimensions\":[\"customer\",\"month\"]}");
        QueryResult r = executor.execute(plan, null);
        assertEquals(1, r.getRowCount());
        Map<String, Object> row = r.getRows().get(0);
        assertEquals("贝塔客户", row.get("customer"));
        assertEquals("2026-09", row.get("month"));
        assertEquals("500", row.get("sales_amount"));
        assertEquals("300", row.get("cost_amount"));
        assertEquals("200", row.get("gross_profit"));
    }

    @Test
    @DisplayName("C02：draft 出库不计入（posted 口径）")
    void draftDeliveryExcluded() {
        QueryPlan plan = validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"order_qty\"]}");
        QueryResult r = executor.execute(plan, null);
        assertEquals(1, r.getRowCount());
        assertEquals("10", r.getRows().get(0).get("order_qty"));
    }

    @Test
    @DisplayName("C02：采购按状态过滤 + 供应商维度")
    void purchaseStatusFilter() {
        QueryPlan plan = validator.validateAndParse(
                "{\"source\":\"purchase\",\"metrics\":[\"order_amount\"],"
                        + "\"dimensions\":[\"supplier\"],\"filters\":{\"status\":\"approved\"}}");
        QueryResult r = executor.execute(plan, null);
        assertEquals(1, r.getRowCount());
        assertEquals("阿尔法供应商", r.getRows().get(0).get("supplier"));
        assertEquals("1000", r.getRows().get(0).get("order_amount"));
    }

    @Test
    @DisplayName("C02：stock 指标与安全库存（含 material 维度）")
    void stockMetrics() {
        QueryPlan total = validator.validateAndParse(
                "{\"source\":\"stock\",\"metrics\":[\"stock_qty\"]}");
        assertEquals("105", executor.execute(total, null).getRows().get(0).get("stock_qty"));

        QueryPlan byMaterial = validator.validateAndParse(
                "{\"source\":\"stock\",\"metrics\":[\"stock_qty\",\"safety_stock\"],"
                        + "\"dimensions\":[\"material\"]}");
        QueryResult r = executor.execute(byMaterial, null);
        assertEquals(2, r.getRowCount());
        for (Map<String, Object> row : r.getRows()) {
            if ("钢材".equals(row.get("material"))) {
                assertEquals("25", row.get("stock_qty"));
                assertEquals("50", row.get("safety_stock"));
            }
        }
    }

    @Test
    @DisplayName("C02：数据域 scope=3 只见本人单据（服务端注入，模型不可指定）")
    void dataScopeFiltersByCreator() {
        String dsl = "{\"source\":\"sales\",\"metrics\":[\"order_amount\"]}";
        QueryPlan plan = validator.validateAndParse(dsl);

        QueryResult user1 = executor.execute(plan, new DslExecutor.DataScope(3, 1L, 10L));
        assertEquals(1, user1.getRowCount());
        assertEquals("1500", user1.getRows().get(0).get("order_amount"));

        QueryResult user2 = executor.execute(plan, new DslExecutor.DataScope(3, 2L, 20L));
        assertEquals(1, user2.getRowCount());
        assertEquals("800", user2.getRows().get(0).get("order_amount"));

        QueryResult none = executor.execute(plan, new DslExecutor.DataScope(3, 999L, null));
        assertEquals(1, none.getRowCount());
        // 无 GROUP BY 的聚合恒返回 1 行：无匹配时金额应为 NULL（口径：不可见即为无数据）
        assertEquals(null, none.getRows().get(0).get("order_amount"));

        QueryResult all = executor.execute(plan, null);
        assertEquals(1, all.getRowCount());
        assertEquals("2300", all.getRows().get(0).get("order_amount"));
    }

    @Test
    @DisplayName("C02：部门数据域 scope=2 按 dept 过滤")
    void dataScopeByDept() {
        QueryPlan plan = validator.validateAndParse(
                "{\"source\":\"sales\",\"metrics\":[\"order_amount\"]}");
        QueryResult dept10 = executor.execute(plan, new DslExecutor.DataScope(2, 99L, 10L));
        assertEquals(1, dept10.getRowCount());
        assertEquals("1500", dept10.getRows().get(0).get("order_amount"));
    }

    @Test
    @DisplayName("C02：dateRange 过滤与 limit 行数上限")
    void dateRangeAndLimit() {
        QueryResult ranged = executor.execute(
                validator.validateAndParse("{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],"
                        + "\"filters\":{\"dateRange\":{\"from\":\"2026-10-01\",\"to\":\"2026-10-31\"}}}"), null);
        // 无维度聚合：无匹配行时返回 1 行 NULL（SQL 语义），数值为空即代表区间内无数据
        assertEquals(null, ranged.getRows().get(0).get("sales_amount"));

        QueryPlan limited = validator.validateAndParse(
                "{\"source\":\"sales\",\"metrics\":[\"order_qty\"],\"limit\":1}");
        assertEquals(1, executor.execute(limited, null).getRowCount());
    }

    @Test
    @DisplayName("C02：非法 DSL 在执行前被白名单拒绝")
    void invalidDslRejectedBeforeExecution() {
        assertThrows(BizException.class, () -> validator.validateAndParse(
                "{\"source\":\"sys_user\",\"metrics\":[\"order_amount\"]}"));
        assertThrows(BizException.class, () -> validator.validateAndParse(
                "{\"source\":\"stock\",\"metrics\":[\"sales_amount\"]}"));
        assertThrows(BizException.class, () -> validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"stock_qty\"],\"dimensions\":[\"supplier\"]}"));
        assertThrows(BizException.class, () -> validator.validateAndParse(
                "{\"source\":\"delivery\",\"metrics\":[\"sales_amount\"],\"filters\":{\"raw\":\"1=1\"}}"));
    }
}
