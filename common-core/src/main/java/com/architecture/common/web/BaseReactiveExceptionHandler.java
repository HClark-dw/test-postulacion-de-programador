package com.architecture.common.web;

import com.architecture.common.error.BusinessException;
import com.architecture.common.error.ErrorCode;
import com.architecture.common.error.ErrorResponse;
import com.architecture.common.trace.TraceConstants;
import com.architecture.common.trace.TraceIdUtils;
import jakarta.validation.ConstraintViolationException;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

/**
 * Shared reactive exception handler translating domain, validation, and unexpected exceptions
 * into the canonical {@link ErrorResponse} format with traceId.
 */
@Slf4j
public abstract class BaseReactiveExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Mono<ResponseEntity<ErrorResponse>> handleBusinessException(
            BusinessException ex, ServerWebExchange exchange) {
        String traceId = resolveTraceId(exchange);
        ErrorCode errorCode = ex.getErrorCode();
        TraceIdUtils.withMdc(traceId, () ->
                log.warn("Business error [{}]: {}", errorCode.getCode(), ex.getMessage())
        );
        return buildResponse(errorCode.getHttpStatus(), errorCode.getCode(), ex.getMessage(), traceId, exchange);
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public Mono<ResponseEntity<ErrorResponse>> handleValidationException(
            WebExchangeBindException ex, ServerWebExchange exchange) {
        String traceId = resolveTraceId(exchange);
        String details = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));
        if (details.isBlank()) {
            details = "Invalid request payload";
        }
        String finalDetails = details;
        TraceIdUtils.withMdc(traceId, () -> log.warn("Validation error: {}", finalDetails));
        return buildResponse(
                ErrorCode.VALIDATION_ERROR.getHttpStatus(),
                ErrorCode.VALIDATION_ERROR.getCode(),
                details,
                traceId,
                exchange
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Mono<ResponseEntity<ErrorResponse>> handleConstraintViolation(
            ConstraintViolationException ex, ServerWebExchange exchange) {
        String traceId = resolveTraceId(exchange);
        String details = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        TraceIdUtils.withMdc(traceId, () -> log.warn("Constraint violation: {}", details));
        return buildResponse(
                ErrorCode.VALIDATION_ERROR.getHttpStatus(),
                ErrorCode.VALIDATION_ERROR.getCode(),
                details,
                traceId,
                exchange
        );
    }

    @ExceptionHandler(ServerWebInputException.class)
    public Mono<ResponseEntity<ErrorResponse>> handleInputException(
            ServerWebInputException ex, ServerWebExchange exchange) {
        String traceId = resolveTraceId(exchange);
        String message = ex.getReason() != null ? ex.getReason() : "Malformed or invalid request input";
        TraceIdUtils.withMdc(traceId, () -> log.warn("Input error: {}", message));
        return buildResponse(
                ErrorCode.VALIDATION_ERROR.getHttpStatus(),
                ErrorCode.VALIDATION_ERROR.getCode(),
                message,
                traceId,
                exchange
        );
    }

    @ExceptionHandler(ResponseStatusException.class)
    public Mono<ResponseEntity<ErrorResponse>> handleResponseStatusException(
            ResponseStatusException ex, ServerWebExchange exchange) {
        String traceId = resolveTraceId(exchange);
        int status = ex.getStatusCode().value();
        ErrorCode mapped = switch (status) {
            case 401 -> ErrorCode.UNAUTHORIZED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 503 -> ErrorCode.SERVICE_UNAVAILABLE;
            default -> status >= 500 ? ErrorCode.INTERNAL_ERROR : ErrorCode.INVALID_REQUEST;
        };
        String message = ex.getReason() != null ? ex.getReason() : ex.getMessage();
        TraceIdUtils.withMdc(traceId, () -> log.warn("HTTP status error [{}]: {}", status, message));
        return buildResponse(status, mapped.getCode(), message, traceId, exchange);
    }

    @ExceptionHandler(Throwable.class)
    public Mono<ResponseEntity<ErrorResponse>> handleUnexpectedException(
            Throwable ex, ServerWebExchange exchange) {
        String traceId = resolveTraceId(exchange);
        TraceIdUtils.withMdc(traceId, () -> log.error("Unhandled internal error", ex));
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                ErrorCode.INTERNAL_ERROR.getCode(),
                "An unexpected internal error occurred",
                traceId,
                exchange
        );
    }

    protected String resolveTraceId(ServerWebExchange exchange) {
        Object attr = exchange.getAttribute(TraceConstants.TRACE_ID_CONTEXT_KEY);
        if (attr != null && !attr.toString().isBlank()) {
            return attr.toString();
        }
        return TraceIdUtils.resolveOrGenerate(
                exchange.getRequest().getHeaders().getFirst(TraceConstants.TRACE_ID_HEADER)
        );
    }

    protected Mono<ResponseEntity<ErrorResponse>> buildResponse(
            int status, String code, String message, String traceId, ServerWebExchange exchange) {
        exchange.getResponse().getHeaders().set(TraceConstants.TRACE_ID_HEADER, traceId);
        ErrorResponse body = ErrorResponse.of(status, code, message, traceId);
        return Mono.just(ResponseEntity.status(status).body(body));
    }
}
