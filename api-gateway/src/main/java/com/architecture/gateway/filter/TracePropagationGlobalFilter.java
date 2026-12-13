package com.architecture.gateway.filter;

import com.architecture.common.trace.TraceConstants;
import com.architecture.common.trace.TraceIdUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Propagates the resolved X-Trace-Id header to downstream microservices.
 */
@Slf4j
@Component
public class TracePropagationGlobalFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        Object attr = exchange.getAttribute(TraceConstants.TRACE_ID_CONTEXT_KEY);
        String traceId = attr != null
                ? attr.toString()
                : TraceIdUtils.resolveOrGenerate(
                        exchange.getRequest().getHeaders().getFirst(TraceConstants.TRACE_ID_HEADER));

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .header(TraceConstants.TRACE_ID_HEADER, traceId)
                .build();

        ServerWebExchange mutatedExchange = exchange.mutate()
                .request(mutatedRequest)
                .build();
        mutatedExchange.getResponse().getHeaders().set(TraceConstants.TRACE_ID_HEADER, traceId);

        TraceIdUtils.withMdc(traceId, () ->
                log.debug("Forwarding request to downstream route: {}", mutatedRequest.getURI().getRawPath())
        );

        return chain.filter(mutatedExchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
