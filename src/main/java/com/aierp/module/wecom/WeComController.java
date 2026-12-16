package com.aierp.module.wecom;

import com.aierp.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 企业微信机器人入口（V18 / Phase D2）：
 * - GET  /api/wecom/callback   URL 验证（明文回显 echostr，permitAll）
 * - POST /api/wecom/callback   接收消息 → 加密被动回复（permitAll）
 * - GET  /api/wecom/status     配置状态（需 ai:use）
 * - POST /api/wecom/push/suggestions 新建议摘要推送群机器人（需 ai:use）
 */
@Tag(name = "企业微信机器人")
@RestController
@RequestMapping("/api/wecom")
public class WeComController {

    private final WeComService weComService;

    public WeComController(WeComService weComService) {
        this.weComService = weComService;
    }

    @GetMapping(value = "/callback", produces = "text/plain;charset=UTF-8")
    public String verify(@RequestParam("msg_signature") String msgSignature,
                         @RequestParam String timestamp,
                         @RequestParam String nonce,
                         @RequestParam String echostr) {
        return weComService.verifyUrl(msgSignature, timestamp, nonce, echostr);
    }

    @PostMapping(value = "/callback", produces = "application/xml;charset=UTF-8")
    public String callback(@RequestParam("msg_signature") String msgSignature,
                           @RequestParam String timestamp,
                           @RequestParam String nonce,
                           @RequestBody String body) {
        return weComService.handleMessage(msgSignature, timestamp, nonce, body);
    }

    @GetMapping("/status")
    @PreAuthorize("@authz.check('ai:use')")
    public ApiResponse<Map<String, Object>> status() {
        return ApiResponse.ok(weComService.status());
    }

    @PostMapping("/push/suggestions")
    @PreAuthorize("@authz.check('ai:use')")
    public ApiResponse<Map<String, Object>> pushSuggestions() {
        return ApiResponse.ok(weComService.pushSuggestions());
    }
}
