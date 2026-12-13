package com.architecture.common.error;

/**
 * Thrown when inventory availability cannot satisfy the requested order quantities.
 */
public class StockInsufficientException extends BusinessException {

    public StockInsufficientException(String message) {
        super(ErrorCode.STOCK_INSUFFICIENT, message);
    }
}
