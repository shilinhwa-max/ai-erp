package com.aierp.common.logging;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * D01：traceId 生成/透传/回收 + 响应头回写。
 */
class TraceIdFilterTest {

    @Test
    void generatesTraceIdAndCleansUp() throws Exception {
        TraceIdFilter filter = new TraceIdFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] seen = new String[1];
        FilterChain chain = (req, res) -> seen[0] = MDC.get(TraceIdFilter.MDC_KEY);

        filter.doFilterInternal(request, response, chain);

        assertNotNull(seen[0]);
        assertEquals(16, seen[0].length());
        assertEquals(seen[0], response.getHeader(TraceIdFilter.HEADER));
        assertNull(MDC.get(TraceIdFilter.MDC_KEY), "请求结束后 MDC 必须清理");
    }

    @Test
    void propagatesUpstreamTraceId() throws Exception {
        TraceIdFilter filter = new TraceIdFilter();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(TraceIdFilter.HEADER, "upstream-trace-01");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String[] seen = new String[1];
        FilterChain chain = (req, res) -> seen[0] = MDC.get(TraceIdFilter.MDC_KEY);

        filter.doFilterInternal(request, response, chain);

        assertEquals("upstream-trace-01", seen[0]);
        assertTrue(response.getHeader(TraceIdFilter.HEADER).equals("upstream-trace-01"));
    }
}
