package com.waregang.receivingservice.idempotency.internal;

import org.jspecify.annotations.Nullable;

/**
 * Serializable HTTP response snapshot stored in Redis for idempotent POST replays.
 */
public record CachedIdempotencyResponse(
        int status,
        @Nullable String contentType,
        String body
) {}
