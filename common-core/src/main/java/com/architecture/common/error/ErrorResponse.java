package com.architecture.common.error;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.Instant;
import lombok.Builder;

/**
 * Standard error response payload enforced across api-gateway, order-service, and inventory-service.
 */
@Builder
public record ErrorResponse(
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        Instant timestamp,
        int status,
        String code,
        String message,
        String traceId
) {

    public static ErrorResponse of(ErrorCode errorCode, String message, String traceId) {
        return new ErrorResponse(
                Instant.now(),
                errorCode.getHttpStatus(),
                errorCode.getCode(),
                message,
                normalizeTraceId(traceId)
        );
    }

    public static ErrorResponse of(int status, String code, String message, String traceId) {
        return new ErrorResponse(
                Instant.now(),
                status,
                code,
                message,
                normalizeTraceId(traceId)
        );
    }

    private static String normalizeTraceId(String traceId) {
        return (traceId != null && !traceId.isBlank()) ? traceId : "N/A";
    }
}
