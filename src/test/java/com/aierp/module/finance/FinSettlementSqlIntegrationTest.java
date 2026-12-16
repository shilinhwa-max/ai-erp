package com.aierp.module.finance;

import com.aierp.module.finance.mapper.FinPayableMapper;
import com.aierp.module.finance.mapper.FinReceivableMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import org.apache.ibatis.datasource.pooled.PooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 核销 SQL 求值顺序回归（MySQL 单表 UPDATE 的 SET 子句从左到右求值，
 * 后续表达式会看到前面赋值后的新值）。
 *
 * 缺陷场景：amount=500 分两次各核销 200 → 累计 400，仍应保持 partial；
 * 修复前（status 的 CASE 写在 settled_amount 累加之后）第二次核销时
 * CASE 读到的 settled_amount 已是 400，加 amt 后 600 >= 500，被误判为 settled。
 *
 * 环境：连接参数取自 MYSQL_HOST/MYSQL_PORT/MYSQL_USER/MYSQL_PASSWORD；
 * 目标库优先 AIERP_TEST_DB，其次 MYSQL_DB，本地默认 aierp_dsl_it；
 * 拒绝在主库 aierp 上运行；MySQL 不可达时整体跳过（assume）。
 * 夹具：仅创建 doc_no 前缀 IT-SETTLE- 的自有行，测试后清理，可重复执行。
 */
class FinSettlementSqlIntegrationTest {

    private static final String HOST = envOr("MYSQL_HOST", "127.0.0.1");
    private static final String PORT = envOr("MYSQL_PORT", "3306");
    private static final String USER = envOr("MYSQL_USER", "aierp");
    private static final String PASS = envOr("MYSQL_PASSWORD", "aierp123456");
    private static final String DB = firstNonBlank(
            System.getenv("AIERP_TEST_DB"), System.getenv("MYSQL_DB"), "aierp_dsl_it");

    private static final String URL = "jdbc:mysql://" + HOST + ":" + PORT + "/" + DB
            + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai"
            + "&useSSL=false&allowPublicKeyRetrieval=true&connectTimeout=3000&socketTimeout=10000";

    private static PooledDataSource ds;
    private static JdbcTemplate jdbc;
    private static SqlSessionFactory factory;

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
                "拒绝在主库 aierp 上执行集成测试（请设置 AIERP_TEST_DB）");

        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            // 可达性探测
        } catch (Exception e) {
            Assumptions.assumeTrue(false, "MySQL 不可达，跳过核销 SQL 集成测试: " + e.getMessage());
        }

        org.flywaydb.core.Flyway flyway = org.flywaydb.core.Flyway.configure()
                .dataSource(URL, USER, PASS)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .load();
        flyway.migrate();

        ds = new PooledDataSource("com.mysql.cj.jdbc.Driver", URL, USER, PASS);
        jdbc = new JdbcTemplate(ds);

        MybatisConfiguration cfg = new MybatisConfiguration();
        cfg.addMapper(FinReceivableMapper.class);
        cfg.addMapper(FinPayableMapper.class);
        cfg.setEnvironment(new Environment("it", new JdbcTransactionFactory(), ds));
        factory = new MybatisSqlSessionFactoryBuilder().build(cfg);
    }

    @AfterAll
    static void tearDown() {
        if (jdbc != null) {
            jdbc.update("DELETE FROM fin_receivable WHERE doc_no LIKE 'IT-SETTLE-%'");
            jdbc.update("DELETE FROM fin_payable WHERE doc_no LIKE 'IT-SETTLE-%'");
        }
        if (ds != null) {
            ds.forceCloseAll();
        }
    }

    @Test
    @DisplayName("应收：两次各核销 200 后态必须为 partial，结清后才 settled（SET 求值顺序回归）")
    void receivablePartialTwiceStaysPartial() {
        long id = insertReceivable("IT-SETTLE-AR-" + System.nanoTime(), "500");
        try (SqlSession s = factory.openSession(true)) {
            FinReceivableMapper m = s.getMapper(FinReceivableMapper.class);

            assertEquals(1, m.applySettlement(id, new BigDecimal("200")));
            assertRow("fin_receivable", id, "200.00", "partial");

            assertEquals(1, m.applySettlement(id, new BigDecimal("200")));
            assertRow("fin_receivable", id, "400.00", "partial");

            assertEquals(0, m.applySettlement(id, new BigDecimal("101")));
            assertRow("fin_receivable", id, "400.00", "partial");

            assertEquals(1, m.applySettlement(id, new BigDecimal("100")));
            assertRow("fin_receivable", id, "500.00", "settled");

            assertEquals(0, m.applySettlement(id, new BigDecimal("1")));
            assertRow("fin_receivable", id, "500.00", "settled");
        }
    }

    @Test
    @DisplayName("应付：同语义回归（partial 累计不被误判 settled）")
    void payablePartialTwiceStaysPartial() {
        long id = insertPayable("IT-SETTLE-AP-" + System.nanoTime(), "1000");
        try (SqlSession s = factory.openSession(true)) {
            FinPayableMapper m = s.getMapper(FinPayableMapper.class);

            assertEquals(1, m.applySettlement(id, new BigDecimal("300")));
            assertRow("fin_payable", id, "300.00", "partial");

            assertEquals(1, m.applySettlement(id, new BigDecimal("300")));
            assertRow("fin_payable", id, "600.00", "partial");

            assertEquals(1, m.applySettlement(id, new BigDecimal("400")));
            assertRow("fin_payable", id, "1000.00", "settled");
        }
    }

    private long insertReceivable(String docNo, String amount) {
        jdbc.update("INSERT INTO fin_receivable (doc_no, customer_id, source_type, source_doc_id,"
                        + " amount, settled_amount, status, due_date, is_deleted)"
                        + " VALUES (?, 90001, 'it', 1, ?, 0, 'open', '2026-12-31', 0)",
                docNo, new BigDecimal(amount));
        return jdbc.queryForObject("SELECT id FROM fin_receivable WHERE doc_no = ?", Long.class, docNo);
    }

    private long insertPayable(String docNo, String amount) {
        jdbc.update("INSERT INTO fin_payable (doc_no, supplier_id, source_type, source_doc_id,"
                        + " amount, settled_amount, status, due_date, is_deleted)"
                        + " VALUES (?, 90001, 'it', 1, ?, 0, 'open', '2026-12-31', 0)",
                docNo, new BigDecimal(amount));
        return jdbc.queryForObject("SELECT id FROM fin_payable WHERE doc_no = ?", Long.class, docNo);
    }

    private void assertRow(String table, long id, String expectedSettled, String expectedStatus) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT settled_amount, status FROM " + table + " WHERE id = ?", id);
        assertEquals(0, new BigDecimal(expectedSettled)
                        .compareTo((BigDecimal) row.get("settled_amount")),
                table + " settled_amount 期望 " + expectedSettled + " 实际 " + row.get("settled_amount"));
        assertEquals(expectedStatus, row.get("status"), table + " status 不符合预期");
    }
}
