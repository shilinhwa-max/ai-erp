package com.aierp.module.finance;

import com.alibaba.excel.EasyExcel;
import com.aierp.module.finance.service.FinanceExcelService;
import com.aierp.module.finance.service.GlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * 财务报表 Excel 导出：使用 Mock 的 GlService 构造报表结构，再读回 xlsx 校验内容。
 */
class FinanceExcelServiceTest {

    private GlService glService;
    private FinanceExcelService service;

    @BeforeEach
    void setUp() {
        glService = Mockito.mock(GlService.class);
        service = new FinanceExcelService(glService);
    }

    @Test
    @DisplayName("试算平衡表导出：表头、数据行与合计行")
    void exportTrialBalance() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("period", "2026-10");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("accountId", 1L);
        row.put("code", "1001");
        row.put("name", "库存现金");
        row.put("direction", 1);
        row.put("opening", new BigDecimal("1000"));
        row.put("debit", new BigDecimal("500"));
        row.put("credit", BigDecimal.ZERO);
        row.put("closing", new BigDecimal("1500"));
        report.put("rows", List.of(row));
        report.put("totalDebit", new BigDecimal("500"));
        report.put("totalCredit", BigDecimal.ZERO);
        report.put("balanced", true);
        when(glService.trialBalance("2026-10")).thenReturn(report);

        byte[] bytes = service.exportTrialBalance("2026-10");
        assertTrue(bytes.length > 0);

        List<Map<Integer, String>> sheet = read(bytes);
        assertEquals(3, sheet.size());
        assertEquals("科目编码", sheet.get(0).get(0));
        assertEquals("期末余额", sheet.get(0).get(6));
        assertEquals("1001", sheet.get(1).get(0));
        assertEquals("库存现金", sheet.get(1).get(1));
        assertEquals("借", sheet.get(1).get(2));
        assertEquals(0, new BigDecimal(sheet.get(1).get(6)).compareTo(new BigDecimal("1500")));
        assertEquals("合计", sheet.get(2).get(0));
        assertEquals(0, new BigDecimal(sheet.get(2).get(4)).compareTo(new BigDecimal("500")));
    }

    @Test
    @DisplayName("利润表导出：收入、费用、合计与净利润")
    void exportIncomeStatement() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("period", "2026-10");
        report.put("revenue", List.of(amountRow("6001", "主营业务收入", "800")));
        report.put("expense", List.of(amountRow("6602", "管理费用", "300")));
        report.put("revenueTotal", new BigDecimal("800"));
        report.put("expenseTotal", new BigDecimal("300"));
        report.put("profit", new BigDecimal("500"));
        when(glService.incomeStatement("2026-10")).thenReturn(report);

        List<Map<Integer, String>> sheet = read(service.exportIncomeStatement("2026-10"));
        assertEquals(6, sheet.size());
        assertEquals("类别", sheet.get(0).get(0));
        assertEquals("收入", sheet.get(1).get(0));
        assertEquals("收入合计", sheet.get(2).get(0));
        assertEquals("费用合计", sheet.get(4).get(0));
        assertEquals("净利润", sheet.get(5).get(0));
        assertEquals(0, new BigDecimal(sheet.get(5).get(3)).compareTo(new BigDecimal("500")));
    }

    @Test
    @DisplayName("资产负债表导出：资产、负债、权益与本年利润")
    void exportBalanceSheet() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("period", "2026-10");
        report.put("assets", List.of(amountRow("1002", "银行存款", "2000")));
        report.put("liabilities", List.of(amountRow("2202", "应付账款", "300")));
        report.put("equities", List.of(amountRow("3001", "实收资本", "1200")));
        report.put("assetsTotal", new BigDecimal("2000"));
        report.put("liabilitiesTotal", new BigDecimal("300"));
        report.put("equitiesTotal", new BigDecimal("1200"));
        report.put("profitTotal", new BigDecimal("500"));
        report.put("balanced", true);
        when(glService.balanceSheet("2026-10")).thenReturn(report);

        List<Map<Integer, String>> sheet = read(service.exportBalanceSheet("2026-10"));
        assertEquals(8, sheet.size());
        assertEquals("类别", sheet.get(0).get(0));
        assertEquals("资产", sheet.get(1).get(0));
        assertEquals("资产合计", sheet.get(2).get(0));
        assertEquals("本年利润", sheet.get(7).get(0));
        assertEquals(0, new BigDecimal(sheet.get(7).get(3)).compareTo(new BigDecimal("500")));
    }

    @Test
    @DisplayName("账龄分析导出：单据、往来单位、到期日与账龄区间")
    void exportAging() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("type", "receivable");
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("docNo", "AR-1");
        row.put("partner", "测试客户");
        row.put("amount", new BigDecimal("800"));
        row.put("dueDate", LocalDate.of(2026, 9, 1));
        row.put("overdueDays", 48L);
        row.put("bucket", "逾期31-60天");
        report.put("rows", List.of(row));
        report.put("total", new BigDecimal("800"));
        when(glService.aging("receivable")).thenReturn(report);

        List<Map<Integer, String>> sheet = read(service.exportAging("receivable"));
        assertEquals(3, sheet.size());
        assertEquals("单据号", sheet.get(0).get(0));
        assertEquals("AR-1", sheet.get(1).get(0));
        assertEquals("测试客户", sheet.get(1).get(1));
        assertEquals("2026-09-01", sheet.get(1).get(3));
        assertEquals("逾期31-60天", sheet.get(1).get(5));
        assertEquals("合计", sheet.get(2).get(0));
    }

    @Test
    @DisplayName("无数据时仍输出表头")
    void exportEmptyReportKeepsHead() {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("period", "2026-11");
        report.put("rows", List.of());
        report.put("totalDebit", BigDecimal.ZERO);
        report.put("totalCredit", BigDecimal.ZERO);
        when(glService.trialBalance("2026-11")).thenReturn(report);

        List<Map<Integer, String>> sheet = read(service.exportTrialBalance("2026-11"));
        assertEquals(1, sheet.size());
        assertEquals("科目编码", sheet.get(0).get(0));
        assertEquals("期末余额", sheet.get(0).get(6));
    }

    private Map<String, Object> amountRow(String code, String name, String amount) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", code);
        row.put("name", name);
        row.put("amount", new BigDecimal(amount));
        return row;
    }

    private List<Map<Integer, String>> read(byte[] bytes) {
        return EasyExcel.read(new ByteArrayInputStream(bytes)).headRowNumber(0).sheet().doReadSync();
    }
}
