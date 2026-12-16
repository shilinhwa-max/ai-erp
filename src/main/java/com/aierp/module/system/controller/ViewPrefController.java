package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.system.dto.ViewCreateReq;
import com.aierp.module.system.dto.ViewPrefSaveReq;
import com.aierp.module.system.dto.ViewUpdateReq;
import com.aierp.module.system.service.ViewPrefService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 用户自定义表格视图偏好（用户视角 P0）。
 * 所有写操作返回与 GET 相同的完整视图数据（columns + views + resolved），前端一次刷新。
 */
@Tag(name = "界面视图偏好")
@RestController
@RequestMapping("/api/system/view-prefs")
@PreAuthorize("@authz.check('viewpref:use')")
public class ViewPrefController {

    private final ViewPrefService service;

    public ViewPrefController(ViewPrefService service) {
        this.service = service;
    }

    @GetMapping("/{tableKey}")
    public ApiResponse<Map<String, Object>> resolve(@PathVariable String tableKey) {
        return ApiResponse.ok(service.resolve(tableKey));
    }

    @PutMapping("/{tableKey}")
    public ApiResponse<Map<String, Object>> saveDefault(@PathVariable String tableKey,
                                                        @Valid @RequestBody ViewPrefSaveReq req) {
        return ApiResponse.ok(service.saveDefault(tableKey, req.getConfig()));
    }

    @PostMapping("/{tableKey}/views")
    public ApiResponse<Map<String, Object>> createView(@PathVariable String tableKey,
                                                       @Valid @RequestBody ViewCreateReq req) {
        return ApiResponse.ok(service.createView(tableKey, req.getName(), req.getConfig()));
    }

    @PutMapping("/views/{id}")
    public ApiResponse<Map<String, Object>> updateView(@PathVariable Long id,
                                                       @Valid @RequestBody ViewUpdateReq req) {
        return ApiResponse.ok(service.updateView(id, req.getName(), req.getConfig()));
    }

    @DeleteMapping("/views/{id}")
    public ApiResponse<Map<String, Object>> deleteView(@PathVariable Long id) {
        return ApiResponse.ok(service.deleteView(id));
    }

    @PostMapping("/views/{id}/default")
    public ApiResponse<Map<String, Object>> setDefault(@PathVariable Long id) {
        return ApiResponse.ok(service.setDefault(id));
    }
}
