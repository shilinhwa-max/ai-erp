package com.aierp.module.base.excel;

import com.aierp.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/**
 * 基础资料 Excel 导入导出：物料 / 客户 / 供应商。
 */
@Tag(name = "基础资料 Excel")
@RestController
@RequestMapping("/api/base/excel")
@PreAuthorize("@authz.check('base:read')")
public class BaseExcelController {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final BaseExcelService service;

    public BaseExcelController(BaseExcelService service) {
        this.service = service;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam String type) {
        return download(service.export(type), type.trim().toLowerCase(Locale.ROOT));
    }

    @PostMapping("/import")
    @PreAuthorize("@authz.check('base:write')")
    public ApiResponse<Map<String, Object>> importFile(@RequestParam String type,
                                                       @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(service.importExcel(type, file));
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
