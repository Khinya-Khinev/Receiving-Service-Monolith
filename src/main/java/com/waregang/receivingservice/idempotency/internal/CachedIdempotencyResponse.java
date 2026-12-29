package com.waregang.receivingservice.idempotency.internal;

import org.jspecify.annotations.Nullable;

/**
 * Serializable HTTP response snapshot stored in Redis for idempotent POST replays.
 */
public record CachedIdempotencyResponse(
        int status,
        @Nullable String contentType,
        String body,
        @Nullable String requestBodyHash
) {
    public CachedIdempotencyResponse(int status, @Nullable String contentType, String body) {
        this(status, contentType, body, null);
    }
}
