package com.architecture.common.trace;

/**
 * Shared constants for distributed trace propagation via HTTP headers, Reactor Context, and Logback MDC.
 */
public final class TraceConstants {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String TRACE_ID_MDC_KEY = "traceId";
    public static final String TRACE_ID_CONTEXT_KEY = "traceId";

    private TraceConstants() {
    }
}
