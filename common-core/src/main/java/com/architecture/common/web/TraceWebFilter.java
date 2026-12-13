package com.architecture.common.web;

import com.architecture.common.trace.TraceConstants;
import com.architecture.common.trace.TraceIdUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * WebFlux filter that resolves or generates X-Trace-Id, propagates it into Reactor Context,
 * and ensures the response header always carries X-Trace-Id.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceWebFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String traceId = TraceIdUtils.resolveOrGenerate(
                exchange.getRequest().getHeaders().getFirst(TraceConstants.TRACE_ID_HEADER)
        );
        exchange.getAttributes().put(TraceConstants.TRACE_ID_CONTEXT_KEY, traceId);
        exchange.getResponse().getHeaders().set(TraceConstants.TRACE_ID_HEADER, traceId);

        return chain.filter(exchange)
                .contextWrite(ctx -> ctx.put(TraceConstants.TRACE_ID_CONTEXT_KEY, traceId));
    }
}
