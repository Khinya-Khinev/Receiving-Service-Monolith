package com.waregang.receiving_service.common.internal.idempotency;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Optional;

@Slf4j

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final Duration KEY_EXPIRATION = Duration.ofMinutes(1);
    private static final String KEY_PREFIX = "idempotency:";
    private static final String LOCKED_VALUE = "LOCKED";

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    /**
     * Attempts to acquire a short-lived processing lock for the given idempotency key.
     */
    public boolean tryLock(String key) {
        return Boolean.TRUE.equals(
                redisTemplate.opsForValue().setIfAbsent(prefixedKey(key), LOCKED_VALUE, KEY_EXPIRATION)
        );
    }

    /**
     * Persists the completed HTTP response (including empty-body responses) under the idempotency key.
     */
    public void storeResponse(String key, CachedIdempotencyResponse response) {
        String serialized = jsonMapper.writeValueAsString(response);
        redisTemplate.opsForValue().set(prefixedKey(key), serialized, KEY_EXPIRATION);
    }

    /**
     * Releases an in-flight idempotency lock so failed requests can be retried with the same key.
     */
    public void releaseLock(String key) {
        redisTemplate.delete(prefixedKey(key));
    }

    /**
     * Looks up the current state (in-flight lock or cached response) for an idempotency key.
     */
    public Optional<IdempotencyLookupResult> getResponse(String idempotencyKey) {
        String fullKey = prefixedKey(idempotencyKey);
        String raw = redisTemplate.opsForValue().get(fullKey);

        if (raw == null)
            return Optional.empty();

        if (LOCKED_VALUE.equals(raw))
            return Optional.of(new IdempotencyLookupResult.Locked());

        try {
            CachedIdempotencyResponse cached = jsonMapper.readValue(raw, CachedIdempotencyResponse.class);
            return Optional.of(new IdempotencyLookupResult.Hit(cached));
        } catch (JacksonException ex) {
            log.warn("Invalid cached idempotency payload for key '{}'; evicting entry", idempotencyKey, ex);
            redisTemplate.delete(fullKey);
            return Optional.empty();
        }
    }

    private static String prefixedKey(String key) {
        return KEY_PREFIX + key;
    }
}