package com.aierp.common.idempotency;

import com.aierp.common.exception.BizException;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 幂等服务状态机（R-09 / 任务 B07）：首次插入、成功重放、同键异参冲突、
 * 处理中/过期接管、失败重试。
 */
@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    static {
        // 纯单测环境无 Spring 启动，手动初始化 MP 实体元数据（LambdaUpdateWrapper 依赖）
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                IdempotencyRecordEntity.class);
    }

    @Mock private IdempotencyRecordMapper mapper;

    private IdempotencyService service;

    private static final Long USER = 7L;
    private static final String OP = "finance.receipt.create";
    private static final String KEY = "key-abc-123";
    private static final String HASH = "hash-same";
    private static final String OTHER_HASH = "hash-other";

    @BeforeEach
    void setUp() {
        service = new IdempotencyService(mapper);
    }

    private IdempotencyRecordEntity record(String status, String hash, LocalDateTime updatedAt) {
        IdempotencyRecordEntity rec = new IdempotencyRecordEntity();
        rec.setId(99L);
        rec.setUserId(USER);
        rec.setOperation(OP);
        rec.setIdempotencyKey(KEY);
        rec.setRequestHash(hash);
        rec.setStatus(status);
        rec.setResponseBody("succeeded".equals(status) ? "{\"code\":200,\"data\":42}" : null);
        rec.setUpdatedAt(updatedAt);
        return rec;
    }

    @Test
    @DisplayName("首次提交插入 processing 记录并放行")
    void firstSubmitInsertsProcessingAndProceeds() {
        when(mapper.insert(any(IdempotencyRecordEntity.class))).thenAnswer(inv -> {
            IdempotencyRecordEntity rec = inv.getArgument(0);
            rec.setId(1L);
            return 1;
        });

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.PROCEED, r.getOutcome());
        assertEquals(1L, r.getRecordId());
        ArgumentCaptor<IdempotencyRecordEntity> captor =
                ArgumentCaptor.forClass(IdempotencyRecordEntity.class);
        verify(mapper).insert(captor.capture());
        assertEquals("processing", captor.getValue().getStatus());
        assertEquals(USER, captor.getValue().getUserId());
        assertEquals(OP, captor.getValue().getOperation());
        assertNotNull(captor.getValue().getCreatedAt());
    }

    @Test
    @DisplayName("同键同参且已成功 → 重放原响应")
    void duplicateSucceededReplaysStoredBody() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mapper.selectOne(any())).thenReturn(record("succeeded", HASH, LocalDateTime.now()));

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.REPLAY, r.getOutcome());
        assertEquals("{\"code\":200,\"data\":42}", r.getResponseBody());
        verify(mapper, never()).update(isNull(), any());
    }

    @Test
    @DisplayName("同键不同请求内容 → 409 冲突")
    void sameKeyDifferentHashConflicts() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mapper.selectOne(any())).thenReturn(record("succeeded", OTHER_HASH, LocalDateTime.now()));

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.CONFLICT, r.getOutcome());
        assertTrue(r.getMessage().contains("不同请求内容"));
    }

    @Test
    @DisplayName("同键请求仍在处理中（未过期）→ 409 稍后重试")
    void inFlightProcessingConflicts() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mapper.selectOne(any()))
                .thenReturn(record("processing", HASH, LocalDateTime.now().minusSeconds(10)));
        when(mapper.update(isNull(), any())).thenReturn(0);

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.CONFLICT, r.getOutcome());
        assertTrue(r.getMessage().contains("处理中"));
    }

    @Test
    @DisplayName("处理中超时（>5 分钟）→ 接管重试放行")
    void staleProcessingIsTakenOver() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mapper.selectOne(any()))
                .thenReturn(record("processing", HASH, LocalDateTime.now().minusMinutes(6)));
        when(mapper.update(isNull(), any())).thenReturn(1);

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.PROCEED, r.getOutcome());
        assertEquals(99L, r.getRecordId());
    }

    @Test
    @DisplayName("上次失败后同参重试 → 重置为 processing 放行")
    void failedRecordCanBeRetried() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mapper.selectOne(any())).thenReturn(record("failed", HASH, LocalDateTime.now()));
        when(mapper.update(isNull(), any())).thenReturn(1);

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.PROCEED, r.getOutcome());
        assertEquals(99L, r.getRecordId());
    }

    @Test
    @DisplayName("失败记录并发重试（状态已被改）→ 冲突")
    void failedRetryRaceConflicts() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"));
        when(mapper.selectOne(any())).thenReturn(record("failed", HASH, LocalDateTime.now()));
        when(mapper.update(isNull(), any())).thenReturn(0);

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.CONFLICT, r.getOutcome());
    }

    @Test
    @DisplayName("记录在竞态中消失 → 重新插入放行")
    void vanishedRecordIsReInserted() {
        when(mapper.insert(any(IdempotencyRecordEntity.class)))
                .thenThrow(new DuplicateKeyException("dup"))
                .thenAnswer(inv -> {
                    IdempotencyRecordEntity rec = inv.getArgument(0);
                    rec.setId(2L);
                    return 1;
                });
        when(mapper.selectOne(any())).thenReturn(null);

        IdempotencyService.BeginResult r = service.begin(USER, OP, KEY, HASH);

        assertEquals(IdempotencyService.Outcome.PROCEED, r.getOutcome());
        assertEquals(2L, r.getRecordId());
    }

    @Test
    @DisplayName("markSucceeded 写入重放体；markFailed 只翻转 processing")
    void markSucceededAndFailedUpdateRecord() {
        service.markSucceeded(5L, "{\"x\":1}");
        verify(mapper).update(isNull(), any());

        service.markFailed(5L);
        verify(mapper, org.mockito.Mockito.times(2)).update(isNull(), any());
    }

    @Test
    @DisplayName("缺少幂等记录时的编程错误统一 500")
    void missingRecordHelperIs500() {
        BizException e = IdempotencyService.missing();
        assertEquals(500, e.getCode());
        assertNotNull(e.getMessage());
    }
}
