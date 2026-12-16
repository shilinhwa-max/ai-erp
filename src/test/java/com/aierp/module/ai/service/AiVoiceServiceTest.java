package com.aierp.module.ai.service;

import com.aierp.common.ratelimit.RateLimiterService;
import com.aierp.common.security.AuthUser;
import com.aierp.module.ai.dto.AiChatReq;
import com.aierp.module.ai.entity.AiConversationEntity;
import com.aierp.module.ai.entity.AiMessageEntity;
import com.aierp.module.ai.gateway.ModelGateway;
import com.aierp.module.ai.mapper.AiConversationMapper;
import com.aierp.module.ai.mapper.AiMessageMapper;
import com.aierp.module.ai.scenario.AiScenario;
import com.aierp.module.ai.scenario.ScenarioRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * V18 语音通道单测：EventSink 事件序列、鉴权/限流/会话/密钥缺失分支。
 */
@ExtendWith(MockitoExtension.class)
class AiVoiceServiceTest {

    @Mock
    private ModelGateway modelGateway;
    @Mock
    private ScenarioRegistry scenarioRegistry;
    @Mock
    private AiConversationMapper conversationMapper;
    @Mock
    private AiMessageMapper messageMapper;
    @Mock
    private RateLimiterService rateLimiter;

    private AiVoiceService service;

    static class RecordingSink implements AiVoiceService.EventSink {
        Map<String, Object> meta;
        final List<String> deltas = new ArrayList<>();
        String doneText;
        Long doneConversationId;
        Integer errorCode;
        String errorMessage;

        @Override
        public void meta(Map<String, Object> payload) {
            this.meta = payload;
        }

        @Override
        public void delta(String text) {
            deltas.add(text);
        }

        @Override
        public void done(String fullText, Long conversationId) {
            this.doneText = fullText;
            this.doneConversationId = conversationId;
        }

        @Override
        public void error(int code, String message) {
            this.errorCode = code;
            this.errorMessage = message;
        }
    }

    @BeforeEach
    void auth() {
        service = new AiVoiceService(modelGateway, scenarioRegistry, conversationMapper, messageMapper, rateLimiter);
        AuthUser user = new AuthUser(1L, "admin", List.of("ADMIN"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private AiChatReq req(Long conversationId) {
        AiChatReq r = new AiChatReq();
        r.setScenario("stock_replenish");
        r.setMessage("库存怎么样");
        r.setConversationId(conversationId);
        return r;
    }

    private AiScenario scenario() {
        AiScenario s = org.mockito.Mockito.mock(AiScenario.class);
        org.mockito.Mockito.lenient().when(s.code()).thenReturn("stock_replenish");
        org.mockito.Mockito.lenient().when(s.name()).thenReturn("库存补货");
        return s;
    }

    @Test
    void happyPathEmitsMetaDeltasDoneAndPersistsMessages() {
        when(rateLimiter.tryAcquire(anyString(), anyInt(), any())).thenReturn(true);
        AiScenario sc = scenario();
        when(scenarioRegistry.get("stock_replenish")).thenReturn(sc);
        doAnswer(inv -> {
            ((AiConversationEntity) inv.getArgument(0)).setId(100L);
            return 1;
        }).when(conversationMapper).insert(any(AiConversationEntity.class));
        when(messageMapper.selectList(any())).thenReturn(List.of());
        doAnswer(inv -> {
            Consumer<String> onDelta = inv.getArgument(1);
            onDelta.accept("库存");
            onDelta.accept("充足。");
            return null;
        }).when(modelGateway).chatStream(any(), any());

        RecordingSink sink = new RecordingSink();
        service.runVoice(req(null), sink);

        assertEquals(100L, sink.meta.get("conversationId"));
        assertEquals("stock_replenish", sink.meta.get("scenario"));
        assertEquals("stream", sink.meta.get("mode"));
        assertEquals(List.of("库存", "充足。"), sink.deltas);
        assertEquals("库存充足。", sink.doneText);
        assertEquals(100L, sink.doneConversationId);
        assertNull(sink.errorCode);

        ArgumentCaptor<AiMessageEntity> captor = ArgumentCaptor.forClass(AiMessageEntity.class);
        org.mockito.Mockito.verify(messageMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        List<AiMessageEntity> saved = captor.getAllValues();
        assertEquals("user", saved.get(0).getRole());
        assertEquals("库存怎么样", saved.get(0).getContent());
        assertEquals("success", saved.get(0).getStatus());
        assertEquals("assistant", saved.get(1).getRole());
        assertEquals("库存充足。", saved.get(1).getContent());
        assertEquals("success", saved.get(1).getStatus());
    }

    @Test
    void missingApiKeyEmits502AndMarksFailedMessage() {
        when(rateLimiter.tryAcquire(anyString(), anyInt(), any())).thenReturn(true);
        AiScenario sc = scenario();
        when(scenarioRegistry.get("stock_replenish")).thenReturn(sc);
        doAnswer(inv -> {
            ((AiConversationEntity) inv.getArgument(0)).setId(100L);
            return 1;
        }).when(conversationMapper).insert(any(AiConversationEntity.class));
        when(messageMapper.selectList(any())).thenReturn(List.of());
        doThrow(new IllegalStateException("DeepSeek api-key 未配置（DEEPSEEK_API_KEY）"))
                .when(modelGateway).chatStream(any(), any());

        RecordingSink sink = new RecordingSink();
        service.runVoice(req(null), sink);

        assertEquals(502, sink.errorCode);
        assertTrue(sink.errorMessage.contains("DeepSeek api-key"));
        assertNull(sink.doneText);

        ArgumentCaptor<AiMessageEntity> captor = ArgumentCaptor.forClass(AiMessageEntity.class);
        org.mockito.Mockito.verify(messageMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        AiMessageEntity failed = captor.getAllValues().get(1);
        assertEquals("failed", failed.getStatus());
        assertTrue(failed.getErrorDetail().contains("api-key"));
    }

    @Test
    void streamCapturesUserFromRequestThread() {
        when(rateLimiter.tryAcquire(anyString(), anyInt(), any())).thenReturn(true);
        AiScenario sc = scenario();
        when(scenarioRegistry.get("stock_replenish")).thenReturn(sc);
        doAnswer(inv -> {
            ((AiConversationEntity) inv.getArgument(0)).setId(200L);
            return 1;
        }).when(conversationMapper).insert(any(AiConversationEntity.class));
        when(messageMapper.selectList(any())).thenReturn(List.of());
        doAnswer(inv -> {
            Consumer<String> onDelta = inv.getArgument(1);
            onDelta.accept("跨线程 OK");
            return null;
        }).when(modelGateway).chatStream(any(), any());

        service.stream(req(null));

        org.mockito.Mockito.verify(messageMapper,
                org.mockito.Mockito.timeout(3000).times(2)).insert(any(AiMessageEntity.class));
    }

    @Test
    void unauthenticatedEmits401() {
        SecurityContextHolder.clearContext();

        RecordingSink sink = new RecordingSink();
        service.runVoice(req(null), sink);

        assertEquals(401, sink.errorCode);
        verifyNoInteractions(modelGateway, scenarioRegistry, conversationMapper, messageMapper);
    }

    @Test
    void rateLimitedEmits429() {
        when(rateLimiter.tryAcquire(eq("ai:chat:1"), anyInt(), any())).thenReturn(false);

        RecordingSink sink = new RecordingSink();
        service.runVoice(req(null), sink);

        assertEquals(429, sink.errorCode);
        verifyNoInteractions(modelGateway, scenarioRegistry);
    }

    @Test
    void unknownConversationEmits404() {
        when(rateLimiter.tryAcquire(anyString(), anyInt(), any())).thenReturn(true);
        AiScenario sc = scenario();
        when(scenarioRegistry.get("stock_replenish")).thenReturn(sc);
        when(conversationMapper.selectById(55L)).thenReturn(null);

        RecordingSink sink = new RecordingSink();
        service.runVoice(req(55L), sink);

        assertEquals(404, sink.errorCode);
        verifyNoInteractions(modelGateway);
    }
}
