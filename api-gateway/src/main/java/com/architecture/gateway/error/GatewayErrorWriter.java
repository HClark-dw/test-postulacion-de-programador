package com.architecture.gateway.error;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ErrorResponse;
import com.architecture.common.trace.TraceConstants;
import com.architecture.common.trace.TraceIdUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayErrorWriter {

    private final ObjectMapper objectMapper;

    public Mono<Void> write(ServerWebExchange exchange, ErrorCode errorCode, String message) {
        return write(exchange, errorCode.getHttpStatus(), errorCode.getCode(), message);
    }

    public Mono<Void> write(ServerWebExchange exchange, int status, String code, String message) {
        String traceId = resolveTraceId(exchange);
        ServerHttpResponse response = exchange.getResponse();

        if (response.isCommitted()) {
            return Mono.empty();
        }

        response.setStatusCode(HttpStatusCode.valueOf(status));
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(TraceConstants.TRACE_ID_HEADER, traceId);

        ErrorResponse errorBody = ErrorResponse.of(status, code, message, traceId);
        byte[] bytes = serialize(errorBody);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    public String resolveTraceId(ServerWebExchange exchange) {
        Object attr = exchange.getAttribute(TraceConstants.TRACE_ID_CONTEXT_KEY);
        if (attr != null && !attr.toString().isBlank()) {
            return attr.toString();
        }
        return TraceIdUtils.resolveOrGenerate(
                exchange.getRequest().getHeaders().getFirst(TraceConstants.TRACE_ID_HEADER)
        );
    }

    private byte[] serialize(ErrorResponse errorBody) {
        try {
            return objectMapper.writeValueAsBytes(errorBody);
        } catch (JsonProcessingException ex) {
            log.error("Failed to serialize ErrorResponse", ex);
            String fallback = String.format(
                    "{\"timestamp\":\"%s\",\"status\":%d,\"code\":\"%s\",\"message\":\"%s\",\"traceId\":\"%s\"}",
                    errorBody.timestamp(), errorBody.status(), errorBody.code(), "Serialization error", errorBody.traceId()
            );
            return fallback.getBytes(StandardCharsets.UTF_8);
        }
    }
}
