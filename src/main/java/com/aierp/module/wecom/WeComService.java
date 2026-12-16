package com.aierp.module.wecom;

import com.aierp.common.exception.BizException;
import com.aierp.module.ai.entity.AiSuggestionEntity;
import com.aierp.module.ai.mapper.AiSuggestionMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 企业微信机器人（V18 / Phase D2）：
 * - 回调：验签 → 解密 → 文本消息路由回复（确定性，无 LLM 依赖）→ 加密被动回复
 * - 推送：新建议摘要群机器人 webhook 推送（需 aierp.wecom.webhook-url）
 */
@Service
public class WeComService {

    private static final Logger log = LoggerFactory.getLogger(WeComService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern ENCRYPT = Pattern.compile("<Encrypt><!\\[CDATA\\[(.*?)]]></Encrypt>", Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("<%s><!\\[CDATA\\[(.*?)]]></%s>", Pattern.DOTALL);

    private final AiSuggestionMapper suggestionMapper;
    private final WeComCrypto crypto;

    @Value("${aierp.wecom.webhook-url:}")
    private String webhookUrl = "";

    public WeComService(AiSuggestionMapper suggestionMapper,
                        @Value("${aierp.wecom.token:}") String token,
                        @Value("${aierp.wecom.encoding-aes-key:}") String encodingAesKey,
                        @Value("${aierp.wecom.corp-id:}") String corpId) {
        this.suggestionMapper = suggestionMapper;
        this.crypto = (token != null && !token.isBlank() && encodingAesKey != null && encodingAesKey.length() == 43)
                ? new WeComCrypto(token, encodingAesKey, corpId)
                : null;
    }

    private String webhook() {
        return webhookUrl == null ? "" : webhookUrl.trim();
    }

    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("callbackConfigured", crypto != null);
        m.put("webhookConfigured", !webhook().isEmpty());
        return m;
    }

    /* ---------- 回调 ---------- */

    public String verifyUrl(String msgSignature, String timestamp, String nonce, String echostr) {
        requireCrypto();
        if (!crypto.verify(msgSignature, timestamp, nonce, echostr)) {
            throw new BizException(400, "企业微信签名校验失败");
        }
        return crypto.decrypt(echostr);
    }

    /** 接收消息 → 路由回复 → 加密被动回复 XML。 */
    public String handleMessage(String msgSignature, String timestamp, String nonce, String bodyXml) {
        requireCrypto();
        Matcher m = ENCRYPT.matcher(bodyXml == null ? "" : bodyXml);
        if (!m.find()) {
            throw new BizException(400, "缺少 Encrypt 节点");
        }
        String encrypted = m.group(1);
        if (!crypto.verify(msgSignature, timestamp, nonce, encrypted)) {
            throw new BizException(400, "企业微信签名校验失败");
        }
        String xml = crypto.decrypt(encrypted);
        String from = tag(xml, "FromUserName");
        String to = tag(xml, "ToUserName");
        String msgType = tag(xml, "MsgType");
        String content = tag(xml, "Content");
        String reply;
        if ("text".equalsIgnoreCase(msgType)) {
            reply = route(content);
        } else {
            reply = "暂只支持文本消息。可回复「建议」查看最新经营建议。";
        }
        return buildEncryptedReply(from, to, reply);
    }

    private String route(String content) {
        String text = content == null ? "" : content.trim();
        if (text.contains("建议") || text.contains("简报") || text.equalsIgnoreCase("brief")) {
            return suggestionDigest();
        }
        if (text.contains("库存") || text.contains("预警")) {
            List<AiSuggestionEntity> list = recentByType("stock_alert");
            return list.isEmpty() ? "当前无安全库存预警。" : list.get(0).getTitle() + "\n" + trim(list.get(0).getContent(), 500);
        }
        if (text.contains("交付") || text.contains("风险")) {
            List<AiSuggestionEntity> list = recentByType("delivery_risk");
            return list.isEmpty() ? "当前无交付风险建议。" : list.get(0).getTitle() + "\n" + trim(list.get(0).getContent(), 500);
        }
        if (text.contains("应收") || text.contains("催收")) {
            List<AiSuggestionEntity> list = recentByType("ar_overdue");
            return list.isEmpty() ? "当前无应收超期建议。" : list.get(0).getTitle() + "\n" + trim(list.get(0).getContent(), 500);
        }
        return "AI-ERP 助手已收到：「" + text + "」\n可回复关键词：建议 / 库存 / 交付 / 应收。更多能力请在控制台「AI 助手」使用。";
    }

    private String suggestionDigest() {
        List<AiSuggestionEntity> list = suggestionMapper.selectList(new LambdaQueryWrapper<AiSuggestionEntity>()
                .eq(AiSuggestionEntity::getStatus, "new")
                .orderByDesc(AiSuggestionEntity::getId)
                .last("LIMIT 10"));
        if (list.isEmpty()) {
            return "当前没有新的经营建议。可回复「库存 / 交付 / 应收」查询历史建议。";
        }
        StringBuilder sb = new StringBuilder("【AI-ERP 经营建议】共 " + list.size() + " 条待读：\n");
        for (AiSuggestionEntity s : list) {
            sb.append("[").append(s.getSeverity()).append("] ").append(s.getTitle()).append('\n');
        }
        return sb.toString().trim();
    }

    private List<AiSuggestionEntity> recentByType(String type) {
        return suggestionMapper.selectList(new LambdaQueryWrapper<AiSuggestionEntity>()
                .eq(AiSuggestionEntity::getType, type)
                .orderByDesc(AiSuggestionEntity::getId)
                .last("LIMIT 1"));
    }

    private String buildEncryptedReply(String toUser, String fromUser, String replyContent) {
        long ts = System.currentTimeMillis() / 1000;
        String nonce = Long.toHexString(Double.doubleToLongBits(Math.random()));
        String plain = "<xml>"
                + "<ToUserName><![CDATA[" + toUser + "]]></ToUserName>"
                + "<FromUserName><![CDATA[" + fromUser + "]]></FromUserName>"
                + "<CreateTime>" + ts + "</CreateTime>"
                + "<MsgType><![CDATA[text]]></MsgType>"
                + "<Content><![CDATA[" + replyContent.replace("]]>", "]]&gt;") + "]]></Content>"
                + "</xml>";
        String encrypt = crypto.encrypt(plain);
        String signature = crypto.signature(String.valueOf(ts), nonce, encrypt);
        return "<xml>"
                + "<Encrypt><![CDATA[" + encrypt + "]]></Encrypt>"
                + "<MsgSignature><![CDATA[" + signature + "]]></MsgSignature>"
                + "<TimeStamp>" + ts + "</TimeStamp>"
                + "<Nonce><![CDATA[" + nonce + "]]></Nonce>"
                + "</xml>";
    }

    /* ---------- 推送 ---------- */

    /** 群机器人推送新建议摘要，成功则标记推送时间。 */
    public Map<String, Object> pushSuggestions() {
        if (webhook().isEmpty()) {
            throw new BizException(400, "未配置企业微信 webhook（aierp.wecom.webhook-url）");
        }
        List<AiSuggestionEntity> list = suggestionMapper.selectList(new LambdaQueryWrapper<AiSuggestionEntity>()
                .eq(AiSuggestionEntity::getStatus, "new")
                .isNull(AiSuggestionEntity::getPushedAt)
                .orderByDesc(AiSuggestionEntity::getId)
                .last("LIMIT 10"));
        if (list.isEmpty()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("pushed", 0);
            m.put("message", "没有未推送的新建议");
            return m;
        }
        StringBuilder sb = new StringBuilder("【AI-ERP 经营建议】共 " + list.size() + " 条：\n");
        for (AiSuggestionEntity s : list) {
            sb.append("[").append(s.getSeverity()).append("] ").append(s.getTitle()).append('\n');
        }
        sb.append("（发送时间 ").append(LocalDateTime.now().withNano(0)).append("）");
        int httpStatus = postWebhook(sb.toString().trim());
        if (httpStatus != 200) {
            throw new BizException(502, "企业微信 webhook 推送失败，HTTP " + httpStatus);
        }
        for (AiSuggestionEntity s : list) {
            s.setPushChannel("wecom");
            s.setPushedAt(LocalDateTime.now());
            suggestionMapper.updateById(s);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("pushed", list.size());
        m.put("httpStatus", httpStatus);
        return m;
    }

    private int postWebhook(String text) {
        try {
            String body = MAPPER.writeValueAsString(Map.of("msgtype", "text", "text", Map.of("content", text)));
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(webhook()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(body, java.nio.charset.StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.warn("wecom webhook status={} body={}", resp.statusCode(), trim(resp.body(), 200));
            }
            return resp.statusCode();
        } catch (Exception e) {
            log.error("wecom webhook 调用失败", e);
            throw new BizException(502, "企业微信 webhook 调用失败: " + e.getMessage());
        }
    }

    /* ---------- 工具 ---------- */

    private void requireCrypto() {
        if (crypto == null) {
            throw new BizException(400, "企业微信回调未配置（aierp.wecom.token / encoding-aes-key）");
        }
    }

    private static String tag(String xml, String name) {
        Matcher m = Pattern.compile(String.format(TAG.pattern(), name, name), Pattern.DOTALL).matcher(xml);
        return m.find() ? m.group(1) : "";
    }

    private static String trim(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
