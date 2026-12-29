package com.waregang.receivingservice.idempotency.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    private static final String KEY = "req-123";
    private static final String PREFIXED_KEY = "idempotency:" + KEY;
    private static final String LOCK_TOKEN = "LOCKED:token-1";

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    private JsonMapper jsonMapper;
    private IdempotencyService idempotencyService;

    @BeforeEach
    void setUp() {
        jsonMapper = JsonMapper.builder().build();
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        idempotencyService = new IdempotencyService(redisTemplate, jsonMapper);
    }

    @Test
    void acquireLock_keyAbsent_setsUniqueLockedTokenWithPrefixAndTtl() {
        when(valueOperations.setIfAbsent(eq(PREFIXED_KEY), startsWith("LOCKED:"), eq(IdempotencyService.LOCK_EXPIRATION)))
                .thenReturn(true);

        Optional<String> token = idempotencyService.acquireLock(KEY);

        assertThat(token).isPresent();
        assertThat(token.get()).startsWith("LOCKED:");
        verify(valueOperations).setIfAbsent(eq(PREFIXED_KEY), eq(token.get()), eq(IdempotencyService.LOCK_EXPIRATION));
    }

    @Test
    void acquireLock_keyAlreadyPresent_returnsEmpty() {
        when(valueOperations.setIfAbsent(eq(PREFIXED_KEY), startsWith("LOCKED:"), eq(IdempotencyService.LOCK_EXPIRATION)))
                .thenReturn(false);

        Optional<String> token = idempotencyService.acquireLock(KEY);

        assertThat(token).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void storeResponse_ownedLock_executesAtomicCompareAndSetScript() {
        CachedIdempotencyResponse response = new CachedIdempotencyResponse(204, null, "");
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of(PREFIXED_KEY)), eq(LOCK_TOKEN), any(), eq(String.valueOf(IdempotencyService.RESPONSE_EXPIRATION.toMillis()))))
                .thenReturn(1L);

        boolean stored = idempotencyService.storeResponse(KEY, LOCK_TOKEN, response);

        assertThat(stored).isTrue();
        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisTemplate).execute(
                any(RedisScript.class),
                eq(List.of(PREFIXED_KEY)),
                eq(LOCK_TOKEN),
                jsonCaptor.capture(),
                eq(String.valueOf(IdempotencyService.RESPONSE_EXPIRATION.toMillis()))
        );
        CachedIdempotencyResponse deserialized = jsonMapper.readValue(
                jsonCaptor.getValue(), CachedIdempotencyResponse.class
        );
        assertThat(deserialized).isEqualTo(response);
    }

    @Test
    @SuppressWarnings("unchecked")
    void storeResponse_lostLock_returnsFalse() {
        CachedIdempotencyResponse response = new CachedIdempotencyResponse(200, "application/json", "{}");
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of(PREFIXED_KEY)), eq(LOCK_TOKEN), any(), any()))
                .thenReturn(0L);

        assertThat(idempotencyService.storeResponse(KEY, LOCK_TOKEN, response)).isFalse();
    }

    @Test
    void getResponse_keyAbsent_returnsEmpty() {
        when(valueOperations.get(PREFIXED_KEY)).thenReturn(null);

        Optional<IdempotencyLookupResult> result = idempotencyService.getResponse(KEY);

        assertThat(result).isEmpty();
    }

    @Test
    void getResponse_lockedSentinelOrToken_returnsLocked() {
        when(valueOperations.get(PREFIXED_KEY)).thenReturn("LOCKED");
        assertThat(idempotencyService.getResponse(KEY)).contains(new IdempotencyLookupResult.Locked());

        when(valueOperations.get(PREFIXED_KEY)).thenReturn(LOCK_TOKEN);
        assertThat(idempotencyService.getResponse(KEY)).contains(new IdempotencyLookupResult.Locked());
    }

    @Test
    void getResponse_validJson_returnsHitWithResponse() {
        CachedIdempotencyResponse expected = new CachedIdempotencyResponse(201, "application/json", "{\"id\":1}");
        String json = jsonMapper.writeValueAsString(expected);
        when(valueOperations.get(PREFIXED_KEY)).thenReturn(json);

        Optional<IdempotencyLookupResult> result = idempotencyService.getResponse(KEY);

        assertThat(result).contains(new IdempotencyLookupResult.Hit(expected));
    }

    @Test
    void getResponse_corruptedJson_evictsEntryAndReturnsEmpty() {
        when(valueOperations.get(PREFIXED_KEY)).thenReturn("{not-valid-json");

        Optional<IdempotencyLookupResult> result = idempotencyService.getResponse(KEY);

        assertThat(result).isEmpty();
        verify(redisTemplate).delete(PREFIXED_KEY);
    }

    @Test
    @SuppressWarnings("unchecked")
    void releaseLock_ownedLock_executesAtomicCompareAndDeleteScript() {
        when(redisTemplate.execute(any(RedisScript.class), eq(List.of(PREFIXED_KEY)), eq(LOCK_TOKEN)))
                .thenReturn(1L);

        boolean released = idempotencyService.releaseLock(KEY, LOCK_TOKEN);

        assertThat(released).isTrue();
        verify(redisTemplate).execute(any(RedisScript.class), eq(List.of(PREFIXED_KEY)), eq(LOCK_TOKEN));
    }
}
