package com.architecture.common.error;

/**
 * Thrown when a downstream reactive HTTP dependency fails or is unavailable.
 */
public class ExternalServiceException extends BusinessException {

    public ExternalServiceException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public ExternalServiceException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }
}
