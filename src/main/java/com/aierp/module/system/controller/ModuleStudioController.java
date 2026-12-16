package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.ModuleFieldsSaveReq;
import com.aierp.module.system.dto.ModuleRecordReq;
import com.aierp.module.system.service.ModuleStudioService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 模块工作台：任意模块的自定义字段 + 通用台账记录。
 * <p>
 * 权限：查看/录入记录=登录即可（业务用户日常操作）；字段设计与套用模板=module:manage（管理员）。
 */
@Tag(name = "模块工作台")
@RestController
@RequestMapping("/api/system/studio")
public class ModuleStudioController {

    private final ModuleStudioService service;

    public ModuleStudioController(ModuleStudioService service) {
        this.service = service;
    }

    @GetMapping("/{code}/schema")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> schema(@PathVariable String code) {
        return ApiResponse.ok(service.schema(code));
    }

    @PutMapping("/{code}/fields")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> saveFields(@PathVariable String code,
                                                       @Valid @RequestBody ModuleFieldsSaveReq req) {
        return ApiResponse.ok(service.saveFields(code, req.getFields()));
    }

    @PostMapping("/{code}/fields/preset")
    @PreAuthorize("@authz.check('module:manage')")
    public ApiResponse<Map<String, Object>> applyPreset(@PathVariable String code,
                                                        @RequestParam(required = false) String preset) {
        return ApiResponse.ok(service.applyPreset(code, preset));
    }

    @GetMapping("/{code}/records")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> records(@PathVariable String code,
                                                    @RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "50") long size,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String status) {
        return ApiResponse.ok(service.listRecords(code, keyword, status, page, size));
    }

    @PostMapping("/{code}/records")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> createRecord(@PathVariable String code,
                                                         @RequestBody ModuleRecordReq req) {
        return ApiResponse.ok(service.createRecord(code, req));
    }

    @PutMapping("/{code}/records/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> updateRecord(@PathVariable String code,
                                                         @PathVariable Long id,
                                                         @RequestBody ModuleRecordReq req) {
        return ApiResponse.ok(service.updateRecord(code, id, req));
    }

    @DeleteMapping("/{code}/records/{id}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> deleteRecord(@PathVariable String code,
                                                         @PathVariable Long id) {
        return ApiResponse.ok(service.deleteRecord(code, id));
    }

    @GetMapping("/{code}/export")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<byte[]> export(@PathVariable String code) {
        String csv = service.exportCsv(code);
        String fileName = code + "-records.csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
