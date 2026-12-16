package com.aierp.module.system.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 经营控制台聚合：全部走参数化 SQL，只读。
 */
@Service
public class DashboardService {

    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<String, Object> summary() {
        LocalDate today = LocalDate.now();
        LocalDate monthStart = today.withDayOfMonth(1);

        Map<String, Object> m = new HashMap<>();
        m.put("todaySales", sumAmount(
                "SELECT COALESCE(SUM(i.price*i.qty),0) FROM sal_delivery_item i" +
                        " JOIN sal_delivery d ON d.id=i.delivery_id AND d.is_deleted=0" +
                        " WHERE d.status='posted' AND d.delivery_date=? AND i.is_deleted=0", today));
        m.put("monthSales", sumAmount(
                "SELECT COALESCE(SUM(i.price*i.qty),0) FROM sal_delivery_item i" +
                        " JOIN sal_delivery d ON d.id=i.delivery_id AND d.is_deleted=0" +
                        " WHERE d.status='posted' AND d.delivery_date BETWEEN ? AND ?", monthStart, today));
        m.put("monthPurchase", sumAmount(
                "SELECT COALESCE(SUM(i.price*i.qty),0) FROM pur_receipt_item i" +
                        " JOIN pur_receipt r ON r.id=i.receipt_id AND r.is_deleted=0" +
                        " WHERE r.status='posted' AND r.receipt_date BETWEEN ? AND ?", monthStart, today));
        m.put("inventoryValue", sumAmount(
                "SELECT COALESCE(SUM(s.qty*s.avg_cost),0) FROM inv_stock s WHERE s.qty<>0"));
        m.put("overdueArCount", count(
                "SELECT COUNT(*) FROM fin_receivable WHERE is_deleted=0" +
                        " AND status IN ('open','partial') AND due_date<?", today));
        m.put("overdueArAmount", sumAmount(
                "SELECT COALESCE(SUM(amount-settled_amount),0) FROM fin_receivable WHERE is_deleted=0" +
                        " AND status IN ('open','partial') AND due_date<?", today));
        m.put("openArAmount", sumAmount(
                "SELECT COALESCE(SUM(amount-settled_amount),0) FROM fin_receivable WHERE is_deleted=0" +
                        " AND status IN ('open','partial')"));
        m.put("openApAmount", sumAmount(
                "SELECT COALESCE(SUM(amount-settled_amount),0) FROM fin_payable WHERE is_deleted=0" +
                        " AND status IN ('open','partial')"));
        m.put("pendingBind", count(
                "SELECT COUNT(*) FROM sys_bind_request WHERE status=0"));
        m.put("lowStockCount", count(
                "SELECT COUNT(*) FROM inv_stock s" +
                        " JOIN base_material m ON m.id=s.material_id AND m.is_deleted=0" +
                        " WHERE s.qty<=IFNULL(m.safety_stock,0) AND m.safety_stock IS NOT NULL"));
        return m;
    }

    /** 近 N 天已过账出库金额趋势 */
    public List<Map<String, Object>> salesTrend(int days) {
        if (days < 1 || days > 90) {
            days = 7;
        }
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(days - 1L);
        return jdbc.queryForList(
                "SELECT d.delivery_date AS d, COALESCE(SUM(i.price*i.qty),0) AS amount" +
                        " FROM sal_delivery_item i" +
                        " JOIN sal_delivery d ON d.id=i.delivery_id AND d.is_deleted=0" +
                        " WHERE d.status='posted' AND d.delivery_date BETWEEN ? AND ? AND i.is_deleted=0" +
                        " GROUP BY d.delivery_date ORDER BY d.delivery_date", start, end);
    }

    /** 客户销售排行（近 90 天已过账出库） */
    public List<Map<String, Object>> customerRank() {
        LocalDate start = LocalDate.now().minusDays(90);
        return jdbc.queryForList(
                "SELECT c.name AS name, COALESCE(SUM(i.price*i.qty),0) AS amount" +
                        " FROM sal_delivery_item i" +
                        " JOIN sal_delivery d ON d.id=i.delivery_id AND d.is_deleted=0" +
                        " LEFT JOIN base_customer c ON c.id=d.customer_id" +
                        " WHERE d.status='posted' AND d.delivery_date>=? AND i.is_deleted=0" +
                        " GROUP BY d.customer_id, c.name ORDER BY amount DESC LIMIT 10", start);
    }

    private BigDecimal sumAmount(String sql, Object... args) {
        BigDecimal v = jdbc.queryForObject(sql, BigDecimal.class, args);
        return v == null ? BigDecimal.ZERO : v;
    }

    private long count(String sql, Object... args) {
        Long v = jdbc.queryForObject(sql, Long.class, args);
        return v == null ? 0L : v;
    }
}
