package com.architecture.gateway.error;

import com.architecture.common.error.ErrorCode;
import com.architecture.common.trace.TraceIdUtils;
import java.net.ConnectException;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Handles gateway-level routing, downstream connectivity, and unexpected exceptions
 * in the mandatory canonical JSON format.
 */
@Slf4j
@Order(-2)
@Component
@RequiredArgsConstructor
public class GlobalGatewayErrorHandler implements ErrorWebExceptionHandler {

    private final GatewayErrorWriter errorWriter;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        String traceId = errorWriter.resolveTraceId(exchange);

        if (ex instanceof ResponseStatusException rse) {
            int status = rse.getStatusCode().value();
            ErrorCode code = mapStatusToCode(status);
            String message = rse.getReason() != null ? rse.getReason() : rse.getMessage();
            TraceIdUtils.withMdc(traceId, () -> log.warn("Gateway HTTP error [{}]: {}", status, message));
            return errorWriter.write(exchange, status, code.getCode(), message);
        }

        if (isConnectivityFailure(ex)) {
            TraceIdUtils.withMdc(traceId, () -> log.error("Downstream service unavailable: {}", ex.getMessage()));
            return errorWriter.write(
                    exchange,
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "Downstream service is temporarily unavailable"
            );
        }

        TraceIdUtils.withMdc(traceId, () -> log.error("Unhandled gateway exception", ex));
        return errorWriter.write(
                exchange,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                ErrorCode.INTERNAL_ERROR.getCode(),
                "An unexpected gateway error occurred"
        );
    }

    private ErrorCode mapStatusToCode(int status) {
        return switch (status) {
            case 401 -> ErrorCode.UNAUTHORIZED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 503, 502, 504 -> ErrorCode.SERVICE_UNAVAILABLE;
            default -> status >= 500 ? ErrorCode.INTERNAL_ERROR : ErrorCode.INVALID_REQUEST;
        };
    }

    private boolean isConnectivityFailure(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ConnectException || current instanceof TimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
