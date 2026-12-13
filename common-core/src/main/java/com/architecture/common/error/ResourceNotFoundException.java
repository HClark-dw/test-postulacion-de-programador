package com.architecture.common.error;

/**
 * Thrown when a requested order or inventory product SKU does not exist.
 */
public class ResourceNotFoundException extends BusinessException {

    public ResourceNotFoundException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
