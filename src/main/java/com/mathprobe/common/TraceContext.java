package com.mathprobe.common;

import org.slf4j.MDC;

/**
 * 链路追踪上下文。
 *
 * <p>每个 HTTP 请求由 {@link TraceIdFilter} 生成 traceId 写入 MDC，日志与响应体共用，
 * 便于按 traceId 串联排障（手册 异常日志 第 5 条）。</p>
 *
 * @author mathprobe
 */
public final class TraceContext {

    public static final String TRACE_ID_KEY = "traceId";

    private TraceContext() {
    }

    /**
     * 获取当前请求的 traceId，非请求线程返回 {@code "-"}。
     *
     * @return traceId
     */
    public static String currentTraceId() {
        String traceId = MDC.get(TRACE_ID_KEY);
        return traceId == null ? "-" : traceId;
    }
}
