package com.architecture.common.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Canonical catalog of application, security, and infrastructure error codes across all services.
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    VALIDATION_ERROR(400, "VALIDATION_ERROR"),
    INVALID_REQUEST(400, "INVALID_REQUEST"),
    UNAUTHORIZED(401, "UNAUTHORIZED"),
    FORBIDDEN(403, "FORBIDDEN"),
    ORDER_NOT_FOUND(404, "ORDER_NOT_FOUND"),
    PRODUCT_NOT_FOUND(404, "PRODUCT_NOT_FOUND"),
    STOCK_INSUFFICIENT(409, "STOCK_INSUFFICIENT"),
    ORDER_ALREADY_CANCELLED(409, "ORDER_ALREADY_CANCELLED"),
    INVALID_ORDER_TRANSITION(409, "INVALID_ORDER_TRANSITION"),
    INVENTORY_SERVICE_UNAVAILABLE(503, "INVENTORY_SERVICE_UNAVAILABLE"),
    SERVICE_UNAVAILABLE(503, "SERVICE_UNAVAILABLE"),
    INTERNAL_ERROR(500, "INTERNAL_ERROR");

    private final int httpStatus;
    private final String code;
}
