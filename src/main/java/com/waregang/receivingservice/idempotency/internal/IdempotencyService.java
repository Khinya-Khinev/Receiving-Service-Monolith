package com.waregang.receivingservice.idempotency.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j

@Service
@RequiredArgsConstructor
public class IdempotencyService {

    static final Duration LOCK_EXPIRATION = Duration.ofMinutes(2);
    static final Duration RESPONSE_EXPIRATION = Duration.ofMinutes(15);

    private static final String KEY_PREFIX = "idempotency:";
    private static final String LOCKED_VALUE = "LOCKED";
    private static final String LOCKED_PREFIX = "LOCKED:";

    private static final RedisScript<Long> RELEASE_LOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private static final RedisScript<Long> STORE_RESPONSE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then redis.call('set', KEYS[1], ARGV[2], 'PX', ARGV[3]) return 1 else return 0 end",
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;

    /**
     * Atomically acquires an ownership-scoped processing lock for the given idempotency key.
     *
     * @return the unique lock owner token if acquired, or empty if the key is already held
     */
    public Optional<String> acquireLock(String key) {
        String lockToken = LOCKED_PREFIX + UUID.randomUUID();
        boolean acquired = Boolean.TRUE.equals(
                redisTemplate.opsForValue().setIfAbsent(prefixedKey(key), lockToken, LOCK_EXPIRATION)
        );
        return acquired ? Optional.of(lockToken) : Optional.empty();
    }

    /**
     * Atomically persists the completed HTTP response only if the caller still owns the lock token.
     */
    public boolean storeResponse(String key, String lockToken, CachedIdempotencyResponse response) {
        String serialized = jsonMapper.writeValueAsString(response);
        Long result = redisTemplate.execute(
                STORE_RESPONSE_SCRIPT,
                List.of(prefixedKey(key)),
                lockToken,
                serialized,
                String.valueOf(RESPONSE_EXPIRATION.toMillis())
        );
        boolean stored = Long.valueOf(1L).equals(result);
        if (!stored) {
            log.warn("Skipped caching response for key '{}' because lock ownership was lost", key);
        }
        return stored;
    }

    /**
     * Atomically releases an in-flight idempotency lock only if the caller still owns the lock token.
     */
    public boolean releaseLock(String key, String lockToken) {
        Long result = redisTemplate.execute(
                RELEASE_LOCK_SCRIPT,
                List.of(prefixedKey(key)),
                lockToken
        );
        return Long.valueOf(1L).equals(result);
    }

    /**
     * Looks up the current state (in-flight lock or cached response) for an idempotency key.
     */
    public Optional<IdempotencyLookupResult> getResponse(String idempotencyKey) {
        String fullKey = prefixedKey(idempotencyKey);
        String raw = redisTemplate.opsForValue().get(fullKey);

        if (raw == null)
            return Optional.empty();

        if (LOCKED_VALUE.equals(raw) || raw.startsWith(LOCKED_PREFIX))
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