package com.waregang.receivingservice.idempotency.internal;

/**
 * Outcome of looking up an idempotency key in Redis.
 */
public sealed interface IdempotencyLookupResult {

    record Locked() implements IdempotencyLookupResult {}

    record Hit(CachedIdempotencyResponse response) implements IdempotencyLookupResult {}
}
