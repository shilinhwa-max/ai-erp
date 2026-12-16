package com.aierp.module.finance.service;

import com.alibaba.excel.EasyExcel;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 财务报表 Excel 导出服务。
 * 报表数据统一取自 {@link GlService}，使用 EasyExcel 动态表头输出。
 */
@Service
public class FinanceExcelService {

    private final GlService glService;

    public FinanceExcelService(GlService glService) {
        this.glService = glService;
    }

    /**
     * 导出试算平衡表。
     */
    public byte[] exportTrialBalance(String period) {
        Map<String, Object> report = glService.trialBalance(period);
        List<List<String>> head = List.of(
                List.of("科目编码"),
                List.of("科目名称"),
                List.of("方向"),
                List.of("期初余额"),
                List.of("本期借方"),
                List.of("本期贷方"),
                List.of("期末余额"));
        List<Map<String, Object>> rows = rowsOf(report.get("rows"));
        List<List<Object>> data = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            data.add(List.of(
                    text(row.get("code")),
                    text(row.get("name")),
                    direction(row.get("direction")),
                    value(row.get("opening")),
                    value(row.get("debit")),
                    value(row.get("credit")),
                    value(row.get("closing"))));
        }
        if (!rows.isEmpty()) {
            data.add(List.of(
                    "合计", "", "", "",
                    value(report.get("totalDebit")),
                    value(report.get("totalCredit")),
                    ""));
        }
        return write("试算平衡表", head, data);
    }

    /**
     * 导出利润表。
     */
    public byte[] exportIncomeStatement(String period) {
        Map<String, Object> report = glService.incomeStatement(period);
        List<List<String>> head = List.of(
                List.of("类别"),
                List.of("科目编码"),
                List.of("科目名称"),
                List.of("金额"));
        List<Map<String, Object>> revenue = rowsOf(report.get("revenue"));
        List<Map<String, Object>> expense = rowsOf(report.get("expense"));
        List<List<Object>> data = new ArrayList<>();
        for (Map<String, Object> row : revenue) {
            data.add(List.of("收入", text(row.get("code")), text(row.get("name")), value(row.get("amount"))));
        }
        if (!revenue.isEmpty()) {
            data.add(List.of("收入合计", "", "", value(report.get("revenueTotal"))));
        }
        for (Map<String, Object> row : expense) {
            data.add(List.of("费用", text(row.get("code")), text(row.get("name")), value(row.get("amount"))));
        }
        if (!expense.isEmpty()) {
            data.add(List.of("费用合计", "", "", value(report.get("expenseTotal"))));
        }
        if (!revenue.isEmpty() || !expense.isEmpty()) {
            data.add(List.of("净利润", "", "", value(report.get("profit"))));
        }
        return write("利润表", head, data);
    }

    /**
     * 导出资产负债表。
     */
    public byte[] exportBalanceSheet(String period) {
        Map<String, Object> report = glService.balanceSheet(period);
        List<List<String>> head = List.of(
                List.of("类别"),
                List.of("科目编码"),
                List.of("科目名称"),
                List.of("金额"));
        List<Map<String, Object>> assets = rowsOf(report.get("assets"));
        List<Map<String, Object>> liabilities = rowsOf(report.get("liabilities"));
        List<Map<String, Object>> equities = rowsOf(report.get("equities"));
        List<List<Object>> data = new ArrayList<>();
        appendSection(data, "资产", assets);
        if (!assets.isEmpty()) {
            data.add(List.of("资产合计", "", "", value(report.get("assetsTotal"))));
        }
        appendSection(data, "负债", liabilities);
        if (!liabilities.isEmpty()) {
            data.add(List.of("负债合计", "", "", value(report.get("liabilitiesTotal"))));
        }
        appendSection(data, "所有者权益", equities);
        if (!equities.isEmpty()) {
            data.add(List.of("所有者权益合计", "", "", value(report.get("equitiesTotal"))));
        }
        if (!assets.isEmpty() || !liabilities.isEmpty() || !equities.isEmpty()) {
            data.add(List.of("本年利润", "", "", value(report.get("profitTotal"))));
        }
        return write("资产负债表", head, data);
    }

    /**
     * 导出账龄分析表。
     */
    public byte[] exportAging(String type) {
        Map<String, Object> report = glService.aging(type);
        List<List<String>> head = List.of(
                List.of("单据号"),
                List.of("往来单位"),
                List.of("金额"),
                List.of("到期日"),
                List.of("逾期天数"),
                List.of("账龄区间"));
        List<Map<String, Object>> rows = rowsOf(report.get("rows"));
        List<List<Object>> data = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            data.add(List.of(
                    text(row.get("docNo")),
                    text(row.get("partner")),
                    value(row.get("amount")),
                    dateText(row.get("dueDate")),
                    value(row.get("overdueDays")),
                    text(row.get("bucket"))));
        }
        if (!rows.isEmpty()) {
            data.add(List.of("合计", "", value(report.get("total")), "", "", ""));
        }
        return write("账龄分析", head, data);
    }

    private void appendSection(List<List<Object>> data, String category, List<Map<String, Object>> rows) {
        for (Map<String, Object> row : rows) {
            data.add(List.of(category, text(row.get("code")), text(row.get("name")), value(row.get("amount"))));
        }
    }

    private byte[] write(String sheetName, List<List<String>> head, List<List<Object>> data) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        EasyExcel.write(output).head(head).sheet(sheetName).doWrite(data);
        return output.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> rowsOf(Object value) {
        if (value instanceof List<?> list) {
            return (List<Map<String, Object>>) list;
        }
        return List.of();
    }

    private String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private Object value(Object value) {
        return value == null ? "" : value;
    }

    private String direction(Object value) {
        if (value instanceof Number number) {
            int flag = number.intValue();
            if (flag == 1) {
                return "借";
            }
            if (flag == 2) {
                return "贷";
            }
        }
        return text(value);
    }

    private String dateText(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof LocalDate date) {
            return date.toString();
        }
        return String.valueOf(value);
    }
}
