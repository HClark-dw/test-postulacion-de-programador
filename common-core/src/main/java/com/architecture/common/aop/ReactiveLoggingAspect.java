package com.architecture.common.aop;

import com.architecture.common.trace.TraceIdUtils;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Non-blocking AOP logging aspect for reactive controllers and services.
 * Preserves Mono/Flux pipelines and propagates traceId into Logback MDC on reactive signals.
 */
@Slf4j
@Aspect
@Component
public class ReactiveLoggingAspect {

    @Pointcut("within(@org.springframework.web.bind.annotation.RestController *) || "
            + "within(@org.springframework.stereotype.Service *)")
    public void reactiveApplicationBeans() {
    }

    @Around("reactiveApplicationBeans()")
    public Object logReactiveExecution(ProceedingJoinPoint joinPoint) throws Throwable {
        String target = joinPoint.getSignature().getDeclaringType().getSimpleName()
                + "." + joinPoint.getSignature().getName();
        long startNanos = System.nanoTime();

        Object result = joinPoint.proceed();

        if (result instanceof Mono<?> mono) {
            return Mono.deferContextual(ctx -> {
                String traceId = TraceIdUtils.extractTraceId(ctx);
                TraceIdUtils.withMdc(traceId, () -> log.debug("Entering {}", target));
                return mono.doOnEach(TraceIdUtils.logOnSignal(signal -> {
                    long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
                    if (signal.isOnError()) {
                        log.warn("Failed {} in {} ms: {}", target, elapsedMs,
                                signal.getThrowable() != null ? signal.getThrowable().getMessage() : "unknown");
                    } else if (signal.isOnComplete()) {
                        log.debug("Completed {} in {} ms", target, elapsedMs);
                    }
                }));
            });
        }

        if (result instanceof Flux<?> flux) {
            return Flux.deferContextual(ctx -> {
                String traceId = TraceIdUtils.extractTraceId(ctx);
                TraceIdUtils.withMdc(traceId, () -> log.debug("Entering stream {}", target));
                return flux.doOnEach(TraceIdUtils.logOnSignal(signal -> {
                    long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
                    if (signal.isOnError()) {
                        log.warn("Failed stream {} in {} ms: {}", target, elapsedMs,
                                signal.getThrowable() != null ? signal.getThrowable().getMessage() : "unknown");
                    } else if (signal.isOnComplete()) {
                        log.debug("Completed stream {} in {} ms", target, elapsedMs);
                    }
                }));
            });
        }

        return result;
    }
}
