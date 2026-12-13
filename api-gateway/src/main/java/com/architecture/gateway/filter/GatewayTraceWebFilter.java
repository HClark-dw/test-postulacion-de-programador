package com.architecture.gateway.filter;

import com.architecture.common.trace.TraceConstants;
import com.architecture.common.trace.TraceIdUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Executes before Spring Security so even rejected 401/403 requests get a consistent X-Trace-Id.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayTraceWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String traceId = TraceIdUtils.resolveOrGenerate(
                exchange.getRequest().getHeaders().getFirst(TraceConstants.TRACE_ID_HEADER)
        );
        exchange.getAttributes().put(TraceConstants.TRACE_ID_CONTEXT_KEY, traceId);
        exchange.getResponse().getHeaders().set(TraceConstants.TRACE_ID_HEADER, traceId);

        TraceIdUtils.withMdc(traceId, () ->
                log.info("Incoming gateway request: {} {}",
                        exchange.getRequest().getMethod(),
                        exchange.getRequest().getURI().getRawPath())
        );

        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(TraceConstants.TRACE_ID_CONTEXT_KEY, traceId));
    }
}
