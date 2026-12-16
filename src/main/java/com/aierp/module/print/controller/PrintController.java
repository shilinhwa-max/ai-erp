package com.aierp.module.print.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.print.dto.TemplateSaveReq;
import com.aierp.module.print.entity.PrintTemplateEntity;
import com.aierp.module.print.service.PrintService;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "打印模板")
@RestController
@RequestMapping("/api/print")
@RequiredArgsConstructor
public class PrintController {

    private final PrintService printService;

    @GetMapping("/template")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<List<PrintTemplateEntity>> templates(@RequestParam(required = false) String bizType) {
        return ApiResponse.ok(printService.list(bizType));
    }

    @GetMapping("/template/{id}")
    @PreAuthorize("@authz.check('system:read')")
    public ApiResponse<PrintTemplateEntity> template(@PathVariable Long id) {
        return ApiResponse.ok(printService.get(id));
    }

    @PostMapping("/template")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<PrintTemplateEntity> create(@RequestBody TemplateSaveReq req) {
        return ApiResponse.ok(printService.save(req, CurrentUser.id()));
    }

    @PutMapping("/template/{id}")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<PrintTemplateEntity> update(@PathVariable Long id, @RequestBody TemplateSaveReq req) {
        return ApiResponse.ok(printService.update(id, req, CurrentUser.id()));
    }

    @DeleteMapping("/template/{id}")
    @PreAuthorize("@authz.check('system:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        printService.delete(id);
        return ApiResponse.ok();
    }

    /** 渲染单据为 HTML（可直接在浏览器打开后另存/打印为 PDF）。 */
    @GetMapping(value = "/render", produces = MediaType.TEXT_HTML_VALUE)
    @PreAuthorize("@authz.check('system:read')")
    public ResponseEntity<String> render(@RequestParam String bizType,
                                         @RequestParam Long bizId,
                                         @RequestParam(required = false) String code) {
        String html = printService.renderHtml(bizType, bizId, code, CurrentUser.id());
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "html", StandardCharsets.UTF_8))
                .body(html);
    }

    /** 渲染单据为 PDF 并下载。 */
    @GetMapping("/pdf")
    @PreAuthorize("@authz.check('system:read')")
    public ResponseEntity<byte[]> pdf(@RequestParam String bizType,
                                      @RequestParam Long bizId,
                                      @RequestParam(required = false) String code) {
        byte[] pdf = printService.exportPdf(bizType, bizId, code, CurrentUser.id());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=" + bizType + "-" + bizId + ".pdf");
        return ResponseEntity.ok().headers(headers).body(pdf);
    }
}
