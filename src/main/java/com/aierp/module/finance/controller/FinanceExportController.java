package com.aierp.module.finance.controller;

import com.aierp.module.finance.service.FinanceExcelService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 财务报表导出：试算平衡 / 利润表 / 资产负债表 / 账龄分析。
 */
@Tag(name = "财务报表导出")
@RestController
@RequestMapping("/api/finance/gl")
@PreAuthorize("@authz.check('finance:read')")
public class FinanceExportController {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final FinanceExcelService service;

    public FinanceExportController(FinanceExcelService service) {
        this.service = service;
    }

    @GetMapping("/trial-balance/export")
    public ResponseEntity<byte[]> exportTrialBalance(@RequestParam(required = false) String period) {
        return download(service.exportTrialBalance(period), "trial-balance");
    }

    @GetMapping("/income-statement/export")
    public ResponseEntity<byte[]> exportIncomeStatement(@RequestParam(required = false) String period) {
        return download(service.exportIncomeStatement(period), "income-statement");
    }

    @GetMapping("/balance-sheet/export")
    public ResponseEntity<byte[]> exportBalanceSheet(@RequestParam(required = false) String period) {
        return download(service.exportBalanceSheet(period), "balance-sheet");
    }

    @GetMapping("/aging/export")
    public ResponseEntity<byte[]> exportAging(@RequestParam(defaultValue = "receivable") String type) {
        return download(service.exportAging(type), "aging");
    }

    private ResponseEntity<byte[]> download(byte[] content, String baseName) {
        String filename = baseName + "-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(XLSX_CONTENT_TYPE))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentLength(content.length)
                .body(content);
    }
}
