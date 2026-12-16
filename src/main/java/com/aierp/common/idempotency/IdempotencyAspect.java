package com.aierp.common.idempotency;

import com.aierp.common.exception.BizException;
import com.aierp.common.response.ApiResponse;
import com.aierp.common.security.CurrentUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 幂等切面：拦截 @Idempotent 写接口（任务 B07 / 流程文件 §5 步骤 2.2）。
 * X-Idempotency-Key 缺失时放行（兼容既有客户端）；携带时按
 * (user, operation, key) 唯一约束做重复提交保护与成功重放。
 */
@Aspect
@Component
@Order(100)
public class IdempotencyAspect {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyAspect.class);

    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    public IdempotencyAspect(IdempotencyService idempotencyService, ObjectMapper objectMapper) {
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
    }

    @Around("@annotation(idempotent)")
    public Object enforce(ProceedingJoinPoint pjp, Idempotent idempotent) throws Throwable {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return pjp.proceed();
        }
        HttpServletRequest request = attrs.getRequest();
        String key = request.getHeader("X-Idempotency-Key");
        if (key == null || key.isBlank()) {
            return pjp.proceed();
        }
        key = key.trim();
        if (key.length() > 128) {
            throw new BizException(400, "X-Idempotency-Key 长度不得超过 128");
        }

        Long userId = CurrentUser.id() == null ? 0L : CurrentUser.id();
        String requestHash = sha256(idempotent.operation() + '|' + userId + '|' + stableArgs(pjp.getArgs()));

        IdempotencyService.BeginResult result =
                idempotencyService.begin(userId, idempotent.operation(), key, requestHash);

        switch (result.getOutcome()) {
            case CONFLICT:
                throw new BizException(409, result.getMessage());
            case REPLAY:
                log.info("幂等重放 operation={} user={} key={}", idempotent.operation(), userId, key);
                if (result.getResponseBody() == null || result.getResponseBody().isBlank()) {
                    return ApiResponse.ok();
                }
                return objectMapper.readValue(result.getResponseBody(), Object.class);
            case PROCEED:
            default:
                try {
                    Object response = pjp.proceed();
                    String body = null;
                    try {
                        String json = objectMapper.writeValueAsString(response);
                        if (json != null && json.length() <= IdempotencyService.MAX_REPLAY_BYTES) {
                            body = json;
                        }
                    } catch (Exception serializeEx) {
                        log.warn("幂等响应序列化失败，仅记录成功状态 operation={}", idempotent.operation());
                    }
                    idempotencyService.markSucceeded(result.getRecordId(), body);
                    return response;
                } catch (Throwable t) {
                    idempotencyService.markFailed(result.getRecordId());
                    throw t;
                }
        }
    }

    private String stableArgs(Object[] args) {
        try {
            return objectMapper.writeValueAsString(args);
        } catch (Exception e) {
            // 参数不可序列化时退化为 类名+hashCode（同一请求仍稳定）
            StringBuilder sb = new StringBuilder();
            for (Object arg : args) {
                sb.append(arg == null ? "null" : arg.getClass().getName() + ':' + arg);
            }
            return sb.toString();
        }
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
