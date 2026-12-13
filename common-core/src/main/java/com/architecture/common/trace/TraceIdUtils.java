package com.architecture.common.trace;

import io.micrometer.context.ContextRegistry;
import io.micrometer.context.ThreadLocalAccessor;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.slf4j.MDC;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Signal;
import reactor.util.context.ContextView;

/**
 * Utilities for generating, resolving, and propagating X-Trace-Id across Reactor Context and SLF4J MDC.
 */
public final class TraceIdUtils {

    private static final AtomicBoolean CONTEXT_PROPAGATION_INITIALIZED = new AtomicBoolean(false);

    private TraceIdUtils() {
    }

    /**
     * Generates a new random UUID trace identifier.
     */
    public static String generate() {
        return UUID.randomUUID().toString();
    }

    /**
     * Returns the trimmed incoming traceId if non-blank, otherwise generates a new UUID.
     */
    public static String resolveOrGenerate(String incomingTraceId) {
        if (incomingTraceId != null && !incomingTraceId.isBlank()) {
            return incomingTraceId.trim();
        }
        return generate();
    }

    /**
     * Enables automatic Reactor-to-MDC context propagation for {@code traceId}.
     * Safe to invoke multiple times across application startup or test suites.
     */
    public static void enableReactiveMdcPropagation() {
        if (CONTEXT_PROPAGATION_INITIALIZED.compareAndSet(false, true)) {
            ContextRegistry.getInstance().registerThreadLocalAccessor(new TraceIdThreadLocalAccessor());
            Hooks.enableAutomaticContextPropagation();
        }
    }

    /**
     * Extracts {@code traceId} from a Reactor {@link ContextView} or falls back to current MDC or "N/A".
     */
    public static String extractTraceId(ContextView contextView) {
        if (contextView != null && contextView.hasKey(TraceConstants.TRACE_ID_CONTEXT_KEY)) {
            Object value = contextView.get(TraceConstants.TRACE_ID_CONTEXT_KEY);
            if (value != null && !value.toString().isBlank()) {
                return value.toString();
            }
        }
        String mdcValue = MDC.get(TraceConstants.TRACE_ID_MDC_KEY);
        return (mdcValue != null && !mdcValue.isBlank()) ? mdcValue : "N/A";
    }

    /**
     * Executes a runnable with {@code traceId} bound to SLF4J MDC and restores previous MDC state afterwards.
     */
    public static void withMdc(String traceId, Runnable action) {
        String previous = MDC.get(TraceConstants.TRACE_ID_MDC_KEY);
        if (traceId != null && !traceId.isBlank()) {
            MDC.put(TraceConstants.TRACE_ID_MDC_KEY, traceId);
        }
        try {
            action.run();
        } finally {
            if (previous != null) {
                MDC.put(TraceConstants.TRACE_ID_MDC_KEY, previous);
            } else {
                MDC.remove(TraceConstants.TRACE_ID_MDC_KEY);
            }
        }
    }

    /**
     * Helper for Reactor {@code doOnEach} operators to ensure MDC has {@code traceId} on signal emission.
     */
    public static <T> Consumer<Signal<T>> logOnSignal(Consumer<Signal<T>> logAction) {
        return signal -> {
            String traceId = extractTraceId(signal.getContextView());
            withMdc(traceId, () -> logAction.accept(signal));
        };
    }

    private static final class TraceIdThreadLocalAccessor implements ThreadLocalAccessor<String> {

        @Override
        public Object key() {
            return TraceConstants.TRACE_ID_CONTEXT_KEY;
        }

        @Override
        public String getValue() {
            return MDC.get(TraceConstants.TRACE_ID_MDC_KEY);
        }

        @Override
        public void setValue(String value) {
            if (value != null) {
                MDC.put(TraceConstants.TRACE_ID_MDC_KEY, value);
            }
        }

        @Override
        public void setValue() {
            MDC.remove(TraceConstants.TRACE_ID_MDC_KEY);
        }
    }
}
