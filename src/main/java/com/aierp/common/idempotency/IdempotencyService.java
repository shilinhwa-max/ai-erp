package com.aierp.common.idempotency;

import lombok.Getter;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.aierp.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;

import java.time.LocalDateTime;

/**
 * 统一幂等服务（R-09 / 任务 B07）。
 * 状态机：processing → succeeded / failed；
 * 同 key 同哈希且已成功 → 重放原响应；同 key 异哈希 → 冲突；
 * processing 超过 5 分钟视为遗留，可被接管重试。
 */
@Service
public class IdempotencyService {

    public static final long STALE_MINUTES = 5;
    public static final int MAX_REPLAY_BYTES = 8192;

    private final IdempotencyRecordMapper mapper;

    public IdempotencyService(IdempotencyRecordMapper mapper) {
        this.mapper = mapper;
    }

    public enum Outcome { PROCEED, REPLAY, CONFLICT }

    @Getter
    public static class BeginResult {
        private final Outcome outcome;
        private final Long recordId;
        private final String responseBody;
        private final String message;

        private BeginResult(Outcome outcome, Long recordId, String responseBody, String message) {
            this.outcome = outcome;
            this.recordId = recordId;
            this.responseBody = responseBody;
            this.message = message;
        }

        static BeginResult proceed(Long id) {
            return new BeginResult(Outcome.PROCEED, id, null, null);
        }

        static BeginResult replay(String body) {
            return new BeginResult(Outcome.REPLAY, null, body, null);
        }

        static BeginResult conflict(String msg) {
            return new BeginResult(Outcome.CONFLICT, null, null, msg);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public BeginResult begin(Long userId, String operation, String key, String requestHash) {
        IdempotencyRecordEntity rec = new IdempotencyRecordEntity();
        rec.setUserId(userId);
        rec.setOperation(operation);
        rec.setIdempotencyKey(key);
        rec.setRequestHash(requestHash);
        rec.setStatus("processing");
        rec.setCreatedAt(LocalDateTime.now());
        rec.setUpdatedAt(LocalDateTime.now());
        try {
            mapper.insert(rec);
            return BeginResult.proceed(rec.getId());
        } catch (DuplicateKeyException e) {
            return handleExisting(userId, operation, key, requestHash);
        }
    }

    private BeginResult handleExisting(Long userId, String operation, String key, String requestHash) {
        IdempotencyRecordEntity existing = mapper.selectOne(new LambdaQueryWrapper<IdempotencyRecordEntity>()
                .eq(IdempotencyRecordEntity::getUserId, userId)
                .eq(IdempotencyRecordEntity::getOperation, operation)
                .eq(IdempotencyRecordEntity::getIdempotencyKey, key));
        if (existing == null) {
            // 记录在竞态中被清理，允许重试一次插入
            IdempotencyRecordEntity rec = new IdempotencyRecordEntity();
            rec.setUserId(userId);
            rec.setOperation(operation);
            rec.setIdempotencyKey(key);
            rec.setRequestHash(requestHash);
            rec.setStatus("processing");
            rec.setCreatedAt(LocalDateTime.now());
            rec.setUpdatedAt(LocalDateTime.now());
            try {
                mapper.insert(rec);
                return BeginResult.proceed(rec.getId());
            } catch (DuplicateKeyException e2) {
                return BeginResult.conflict("相同请求正在处理中，请稍后重试");
            }
        }
        if (!existing.getRequestHash().equals(requestHash)) {
            return BeginResult.conflict("幂等键已被不同请求内容使用（同 key 不同参数）");
        }
        if ("succeeded".equals(existing.getStatus())) {
            return BeginResult.replay(existing.getResponseBody());
        }
        if ("processing".equals(existing.getStatus())) {
            int taken = mapper.update(null, new LambdaUpdateWrapper<IdempotencyRecordEntity>()
                    .eq(IdempotencyRecordEntity::getId, existing.getId())
                    .eq(IdempotencyRecordEntity::getStatus, "processing")
                    .lt(IdempotencyRecordEntity::getUpdatedAt, LocalDateTime.now().minusMinutes(STALE_MINUTES))
                    .set(IdempotencyRecordEntity::getUpdatedAt, LocalDateTime.now()));
            if (taken == 1) {
                return BeginResult.proceed(existing.getId());
            }
            return BeginResult.conflict("相同请求正在处理中，请稍后重试");
        }
        // failed → 允许按原参数重试
        int retried = mapper.update(null, new LambdaUpdateWrapper<IdempotencyRecordEntity>()
                .eq(IdempotencyRecordEntity::getId, existing.getId())
                .eq(IdempotencyRecordEntity::getStatus, "failed")
                .eq(IdempotencyRecordEntity::getRequestHash, requestHash)
                .set(IdempotencyRecordEntity::getStatus, "processing")
                .set(IdempotencyRecordEntity::getUpdatedAt, LocalDateTime.now()));
        if (retried == 1) {
            return BeginResult.proceed(existing.getId());
        }
        return BeginResult.conflict("请求状态冲突，请稍后重试");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSucceeded(Long recordId, String responseBody) {
        mapper.update(null, new LambdaUpdateWrapper<IdempotencyRecordEntity>()
                .eq(IdempotencyRecordEntity::getId, recordId)
                .set(IdempotencyRecordEntity::getStatus, "succeeded")
                .set(IdempotencyRecordEntity::getResponseBody, responseBody)
                .set(IdempotencyRecordEntity::getUpdatedAt, LocalDateTime.now()));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long recordId) {
        mapper.update(null, new LambdaUpdateWrapper<IdempotencyRecordEntity>()
                .eq(IdempotencyRecordEntity::getId, recordId)
                .eq(IdempotencyRecordEntity::getStatus, "processing")
                .set(IdempotencyRecordEntity::getStatus, "failed")
                .set(IdempotencyRecordEntity::getUpdatedAt, LocalDateTime.now()));
    }

    /** 记录不存在等编程错误时的统一异常 */
    public static BizException missing() {
        return new BizException(500, "幂等记录缺失");
    }
}
