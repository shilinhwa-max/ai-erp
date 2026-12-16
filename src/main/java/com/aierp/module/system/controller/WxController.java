package com.aierp.module.system.controller;

import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.aierp.module.system.dto.WxBindApproveReq;
import com.aierp.module.system.dto.WxBindReq;
import com.aierp.module.system.dto.WxLoginResp;
import com.aierp.module.system.entity.SysBindRequest;
import com.aierp.module.system.service.WxService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "微信小程序")
@RestController
@RequestMapping("/api/wx")
public class WxController {

    private final WxService wxService;

    public WxController(WxService wxService) {
        this.wxService = wxService;
    }

    /** 小程序登录：code → BOUND（直接下发令牌）/ NEED_BIND（发绑定令牌）/ PENDING（待审批） */
    @PostMapping("/login")
    public ApiResponse<WxLoginResp> login(@RequestBody Map<String, String> body) {
        return ApiResponse.ok(wxService.login(body.get("code")));
    }

    /** 提交绑定申请（需有效 bindToken + ERP 账密）→ 待管理员审批 */
    @PostMapping("/bind")
    public ApiResponse<Void> bind(@Valid @RequestBody WxBindReq req) {
        wxService.bind(req.getBindToken(), req);
        return ApiResponse.ok();
    }

    /** 绑定申请列表（PC 管理员） */
    @GetMapping("/bind/requests")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<SysBindRequest>> listRequests(
            @RequestParam(required = false) Integer status) {
        return ApiResponse.ok(wxService.listRequests(status));
    }

    /** 审批绑定申请（PC 管理员） */
    @PostMapping("/bind/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> approve(@Valid @RequestBody WxBindApproveReq req) {
        wxService.approve(req.getId(), req.getPass(), CurrentUser.id());
        return ApiResponse.ok();
    }
}
