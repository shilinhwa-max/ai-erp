package com.aierp.module.mfg.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.module.mfg.service.MrpService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "生产-需求规划 MRP")
@RestController
@RequestMapping("/api/mfg/mrp")
@PreAuthorize("@authz.check('mfg:read')")
public class MrpController {

    private final MrpService mrpService;

    public MrpController(MrpService mrpService) {
        this.mrpService = mrpService;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> plan(@RequestParam(defaultValue = "true") boolean expandBom) {
        return ApiResponse.ok(mrpService.plan(expandBom));
    }
}
