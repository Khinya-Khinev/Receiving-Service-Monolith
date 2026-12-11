package com.waregang.receivingservice.idempotency;

public class MissingIdempotencyHeaderException extends RuntimeException {
    public MissingIdempotencyHeaderException(String message) {
        super(message);
    }
}
