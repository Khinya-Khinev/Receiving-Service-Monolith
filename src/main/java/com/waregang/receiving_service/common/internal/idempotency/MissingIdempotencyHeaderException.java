package com.waregang.receiving_service.common.internal.idempotency;

public class MissingIdempotencyHeaderException extends RuntimeException {
    public MissingIdempotencyHeaderException(String message) {
        super(message);
    }
}
