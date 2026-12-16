package com.aierp.common.idempotency;

import com.aierp.common.exception.BizException;
import com.aierp.common.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 幂等切面（R-09 / 任务 B07）：无 key 放行、成功重放不重复执行、
 * 冲突抛 409、成功落库、异常标记失败。
 */
@ExtendWith(MockitoExtension.class)
class IdempotencyAspectTest {

    @Mock private IdempotencyService idempotencyService;
    @Mock private ProceedingJoinPoint pjp;

    private IdempotencyAspect aspect;
    private MockHttpServletRequest request;
    private Idempotent annotation;

    static class Target {
        @Idempotent(operation = "test.op")
        public Object run(String arg) {
            return null;
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        aspect = new IdempotencyAspect(idempotencyService, new ObjectMapper());
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        Method m = Target.class.getDeclaredMethod("run", String.class);
        annotation = m.getAnnotation(Idempotent.class);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    @DisplayName("缺少 X-Idempotency-Key → 直接放行，不触碰幂等服务")
    void missingKeyProceedsDirectly() throws Throwable {
        Object expected = ApiResponse.ok(1L);
        when(pjp.proceed()).thenReturn(expected);

        Object result = aspect.enforce(pjp, annotation);

        assertEquals(expected, result);
        verify(idempotencyService, never()).begin(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("携带 key 且首次执行 → proceed 并落库 succeeded")
    void withKeyFirstExecutionProceedsAndMarksSucceeded() throws Throwable {
        request.addHeader("X-Idempotency-Key", "k-1");
        when(idempotencyService.begin(eq(0L), eq("test.op"), eq("k-1"), anyString()))
                .thenReturn(IdempotencyService.BeginResult.proceed(11L));
        Object expected = ApiResponse.ok(42L);
        when(pjp.proceed()).thenReturn(expected);

        Object result = aspect.enforce(pjp, annotation);

        assertEquals(expected, result);
        ArgumentCaptor<String> hashCaptor = ArgumentCaptor.forClass(String.class);
        verify(idempotencyService).begin(eq(0L), eq("test.op"), eq("k-1"), hashCaptor.capture());
        assertEquals(64, hashCaptor.getValue().length());
        verify(idempotencyService).markSucceeded(eq(11L), anyString());
        verify(idempotencyService, never()).markFailed(anyLong());
    }

    @Test
    @DisplayName("同键重放 → 返回原响应且不重复执行业务")
    void replayReturnsStoredBodyWithoutExecuting() throws Throwable {
        request.addHeader("X-Idempotency-Key", "k-1");
        when(idempotencyService.begin(anyLong(), anyString(), eq("k-1"), anyString()))
                .thenReturn(IdempotencyService.BeginResult.replay(
                        "{\"code\":200,\"message\":\"success\",\"data\":42}"));

        Object result = aspect.enforce(pjp, annotation);

        assertNotNull(result);
        assertEquals(200, ((java.util.Map<?, ?>) result).get("code"));
        verify(pjp, never()).proceed();
        verify(idempotencyService, never()).markSucceeded(anyLong(), anyString());
    }

    @Test
    @DisplayName("冲突（同键异参/处理中）→ 抛 409 业务异常")
    void conflictThrows409() {
        request.addHeader("X-Idempotency-Key", "k-1");
        when(idempotencyService.begin(anyLong(), anyString(), eq("k-1"), anyString()))
                .thenReturn(IdempotencyService.BeginResult.conflict("幂等键已被不同请求内容使用"));

        BizException e = assertThrows(BizException.class, () -> aspect.enforce(pjp, annotation));

        assertEquals(409, e.getCode());
    }

    @Test
    @DisplayName("业务执行异常 → 标记失败并原样抛出")
    void businessFailureMarksFailed() throws Throwable {
        request.addHeader("X-Idempotency-Key", "k-1");
        when(idempotencyService.begin(anyLong(), anyString(), eq("k-1"), anyString()))
                .thenReturn(IdempotencyService.BeginResult.proceed(11L));
        when(pjp.proceed()).thenThrow(new IllegalStateException("boom"));

        assertThrows(IllegalStateException.class, () -> aspect.enforce(pjp, annotation));

        verify(idempotencyService).markFailed(11L);
        verify(idempotencyService, never()).markSucceeded(anyLong(), anyString());
    }

    @Test
    @DisplayName("超长幂等键 → 400 拒绝")
    void oversizedKeyRejected() {
        request.addHeader("X-Idempotency-Key", "x".repeat(200));

        BizException e = assertThrows(BizException.class, () -> aspect.enforce(pjp, annotation));

        assertEquals(400, e.getCode());
    }
}
