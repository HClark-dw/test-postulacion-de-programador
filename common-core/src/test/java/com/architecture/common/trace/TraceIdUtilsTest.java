package com.architecture.common.trace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class TraceIdUtilsTest {

    @Test
    void resolveOrGenerateUsesIncomingValueWhenPresent() {
        String resolved = TraceIdUtils.resolveOrGenerate("  trace-123  ");
        assertEquals("trace-123", resolved);
    }

    @Test
    void resolveOrGenerateCreatesUuidWhenBlankOrNull() {
        String fromNull = TraceIdUtils.resolveOrGenerate(null);
        String fromBlank = TraceIdUtils.resolveOrGenerate("   ");

        assertNotNull(fromNull);
        assertFalse(fromNull.isBlank());
        assertNotNull(fromBlank);
        assertFalse(fromBlank.isBlank());
    }

    @Test
    void withMdcSetsAndRestoresTraceId() {
        MDC.remove(TraceConstants.TRACE_ID_MDC_KEY);
        TraceIdUtils.withMdc("abc-999", () ->
                assertEquals("abc-999", MDC.get(TraceConstants.TRACE_ID_MDC_KEY))
        );
        assertNull(MDC.get(TraceConstants.TRACE_ID_MDC_KEY));
    }

    @Test
    void extractTraceIdReadsReactorContext() {
        Mono<String> mono = Mono.deferContextual(ctx -> Mono.just(TraceIdUtils.extractTraceId(ctx)))
                .contextWrite(ctx -> ctx.put(TraceConstants.TRACE_ID_CONTEXT_KEY, "ctx-trace-42"));

        StepVerifier.create(mono)
                .expectNext("ctx-trace-42")
                .verifyComplete();
    }
}
