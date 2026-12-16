package com.aierp.module.wecom;

import com.aierp.common.security.AuthUser;
import com.aierp.common.security.JwtUtil;
import com.aierp.module.ai.entity.AiSuggestionEntity;
import com.aierp.module.ai.mapper.AiSuggestionMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * V18 阶段 D2 验收：企业微信链路端到端（加密回环在本地完成，不依赖真实企业号）——
 * URL 验证明文回显 / 文本消息加密被动回复 / 签名校验失败 400 / 未配置 webhook 400 /
 * webhook 推送（本地 HttpServer 桩）标记 pushed_at / 状态端点。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "aierp.jwt.secret=wecom-flow-secret-0123456789abcdef012345678",
        "aierp.wecom.token=smoke-token",
        "aierp.wecom.encoding-aes-key=abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG",
        "aierp.wecom.corp-id=corp-smoke",
        "aierp.wecom.webhook-url="
})
@Transactional
class WeComIntegrationTest {

    private static final String TOKEN = "smoke-token";
    private static final String KEY43 = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";
    private static final String CORP = "corp-smoke";
    private static final ObjectMapper M = new ObjectMapper();
    private static final Pattern ENCRYPT = Pattern.compile("<Encrypt><!\\[CDATA\\[(.*?)]]></Encrypt>", Pattern.DOTALL);
    private static final Pattern MSG_SIG = Pattern.compile("<MsgSignature><!\\[CDATA\\[(.*?)]]></MsgSignature>", Pattern.DOTALL);
    private static final Pattern TIME_STAMP = Pattern.compile("<TimeStamp>(\\d+)</TimeStamp>");
    private static final Pattern NONCE = Pattern.compile("<Nonce><!\\[CDATA\\[(.*?)]]></Nonce>", Pattern.DOTALL);

    @Autowired MockMvc mockMvc;
    @Autowired WeComService weComService;
    @Autowired AiSuggestionMapper suggestionMapper;
    @Autowired JwtUtil jwtUtil;

    private String token;
    private WeComCrypto crypto;

    @BeforeEach
    void setUp() {
        crypto = new WeComCrypto(TOKEN, KEY43, CORP);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthUser(1L, "admin", List.of("ADMIN")), null,
                List.of(new SimpleGrantedAuthority("*"), new SimpleGrantedAuthority("ROLE_ADMIN"))));
        token = jwtUtil.createToken(1L, "admin", List.of("ADMIN"), List.of("*"));
        ReflectionTestUtils.setField(weComService, "webhookUrl", "");

        AiSuggestionEntity s = new AiSuggestionEntity();
        s.setType("stock_alert");
        s.setSeverity("warn");
        s.setTitle("WX-建议-标题：安全库存预警 1 项");
        s.setContent("M-1 现存 1 / 安全 10，缺口 9");
        s.setEvidenceJson("{}");
        s.setDedupKey("wx-it:" + System.nanoTime());
        s.setStatus("new");
        s.setSource("rule");
        suggestionMapper.insert(s);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        ReflectionTestUtils.setField(weComService, "webhookUrl", "");
    }

    private String plainMessageXml(String msgType, String content) {
        return "<xml><ToUserName><![CDATA[" + CORP + "]]></ToUserName>"
                + "<FromUserName><![CDATA[u-001]]></FromUserName>"
                + "<CreateTime>1700000000</CreateTime>"
                + "<MsgType><![CDATA[" + msgType + "]]></MsgType>"
                + "<Content><![CDATA[" + content + "]]></Content>"
                + "<MsgId>1</MsgId></xml>";
    }

    private String postCallback(String msgType, String content) throws Exception {
        String enc = crypto.encrypt(plainMessageXml(msgType, content));
        return postEncrypted(enc, "1700000000", "n-1");
    }

    private String postEncrypted(String enc, String ts, String nonce) throws Exception {
        String sig = crypto.signature(ts, nonce, enc);
        String body = "<xml><Encrypt><![CDATA[" + enc + "]]></Encrypt></xml>";
        MvcResult res = mockMvc.perform(post("/api/wecom/callback")
                        .param("msg_signature", sig)
                        .param("timestamp", ts)
                        .param("nonce", nonce)
                        .contentType(MediaType.APPLICATION_XML)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return res.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String decryptReply(String replyXml) {
        Matcher m = ENCRYPT.matcher(replyXml);
        assertTrue(m.find(), "回复应包含 Encrypt 节点: " + replyXml);
        return crypto.decrypt(m.group(1));
    }

    @Test
    void verifyUrlEchoesDecryptedEchostr() throws Exception {
        String echostr = crypto.encrypt("ping-ok-123");
        String sig = crypto.signature("1700000000", "n-1", echostr);

        MvcResult res = mockMvc.perform(get("/api/wecom/callback")
                        .param("msg_signature", sig)
                        .param("timestamp", "1700000000")
                        .param("nonce", "n-1")
                        .param("echostr", echostr))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("ping-ok-123", res.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void verifyUrlWithBadSignatureReturnsBizCode400() throws Exception {
        String echostr = crypto.encrypt("ping-ok-123");
        MvcResult res = mockMvc.perform(get("/api/wecom/callback")
                        .param("msg_signature", "deadbeef")
                        .param("timestamp", "1700000000")
                        .param("nonce", "n-1")
                        .param("echostr", echostr))
                .andReturn();
        JsonNode body = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(400, body.path("code").asInt());
        assertTrue(body.path("message").asText().contains("签名"));
    }

    @Test
    void textBriefMessageReturnsEncryptedDigestWithSignature() throws Exception {
        String replyXml = postCallback("text", "建议");

        assertTrue(replyXml.startsWith("<xml>"));
        Matcher sigM = MSG_SIG.matcher(replyXml);
        Matcher tsM = TIME_STAMP.matcher(replyXml);
        Matcher nonceM = NONCE.matcher(replyXml);
        assertTrue(sigM.find() && tsM.find() && nonceM.find());
        assertTrue(crypto.verify(sigM.group(1), tsM.group(1), nonceM.group(1),
                ENCRYPT.matcher(replyXml).results().findFirst().orElseThrow().group(1)));

        String plain = decryptReply(replyXml);
        assertTrue(plain.contains("WX-建议-标题"), "回复应包含建议标题: " + plain);
        assertTrue(plain.contains("【AI-ERP 经营建议】"));
        assertTrue(plain.contains("<ToUserName><![CDATA[u-001]]></ToUserName>"), "被动回复方向应反转");
    }

    @Test
    void keywordStockReturnsLatestSuggestion() throws Exception {
        String plain = decryptReply(postCallback("text", "库存"));
        assertTrue(plain.contains("WX-建议-标题"));
    }

    @Test
    void nonTextMessageGetsFriendlyReply() throws Exception {
        String plain = decryptReply(postCallback("image", ""));
        assertTrue(plain.contains("暂只支持文本消息"));
    }

    @Test
    void pushWithoutWebhookReturns400() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/wecom/push/suggestions")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(400, body.path("code").asInt());
        assertTrue(body.path("message").asText().contains("webhook"));
    }

    @Test
    void pushWithStubWebhookMarksPushedAt() throws Exception {
        AtomicReference<String> received = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", ex -> {
            received.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"errcode\":0,\"errmsg\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, resp.length);
            ex.getResponseBody().write(resp);
            ex.close();
        });
        server.start();
        try {
            ReflectionTestUtils.setField(weComService, "webhookUrl",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/hook");

            MvcResult res = mockMvc.perform(post("/api/wecom/push/suggestions")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode body = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8));
            assertEquals(200, body.path("code").asInt());
            assertTrue(body.path("data").path("pushed").asInt() >= 1);

            assertNotNull(received.get(), "桩服务应收到推送");
            JsonNode sent = M.readTree(received.get());
            assertEquals("text", sent.path("msgtype").asText());
            assertTrue(sent.path("text").path("content").asText().contains("WX-建议-标题"));

            AiSuggestionEntity latest = suggestionMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<AiSuggestionEntity>()
                            .eq(AiSuggestionEntity::getType, "stock_alert")
                            .likeRight(AiSuggestionEntity::getDedupKey, "wx-it:")
                            .orderByDesc(AiSuggestionEntity::getId).last("LIMIT 1"));
            assertNotNull(latest.getPushedAt());
            assertEquals("wecom", latest.getPushChannel());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void statusEndpointReportsConfiguration() throws Exception {
        MvcResult res = mockMvc.perform(get("/api/wecom/status")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = M.readTree(res.getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
        assertTrue(data.path("callbackConfigured").asBoolean());
        assertEquals(false, data.path("webhookConfigured").asBoolean());
    }
}
