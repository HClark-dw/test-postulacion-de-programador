package com.architecture.common.error;

/**
 * Thrown when an order state transition is disallowed or an already cancelled order is cancelled again.
 */
public class InvalidOrderTransitionException extends BusinessException {

    public InvalidOrderTransitionException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
