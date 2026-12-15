package com.waregang.receivingservice.idempotency.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    private static final String KEY = "req-123";
    private static final String PREFIXED_KEY = "idempotency:" + KEY;
    private static final Duration EXPECTED_TTL = Duration.ofMinutes(1);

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
    void tryLock_keyAbsent_setsLockedValueWithPrefixAndTtl() {
        when(valueOperations.setIfAbsent(PREFIXED_KEY, "LOCKED", EXPECTED_TTL)).thenReturn(true);

        boolean acquired = idempotencyService.tryLock(KEY);

        assertThat(acquired).isTrue();
        verify(valueOperations).setIfAbsent(PREFIXED_KEY, "LOCKED", EXPECTED_TTL);
    }

    @Test
    void tryLock_keyAlreadyPresent_returnsFalse() {
        when(valueOperations.setIfAbsent(PREFIXED_KEY, "LOCKED", EXPECTED_TTL)).thenReturn(false);

        boolean acquired = idempotencyService.tryLock(KEY);

        assertThat(acquired).isFalse();
    }

    @Test
    void storeResponse_voidResponse_serializesStatusAndEmptyBody() {
        CachedIdempotencyResponse response = new CachedIdempotencyResponse(204, null, "");

        idempotencyService.storeResponse(KEY, response);

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq(PREFIXED_KEY), jsonCaptor.capture(), eq(EXPECTED_TTL));
        CachedIdempotencyResponse deserialized = jsonMapper.readValue(
                jsonCaptor.getValue(), CachedIdempotencyResponse.class
        );
        assertThat(deserialized).isEqualTo(response);
    }

    @Test
    void getResponse_keyAbsent_returnsEmpty() {
        when(valueOperations.get(PREFIXED_KEY)).thenReturn(null);

        Optional<IdempotencyLookupResult> result = idempotencyService.getResponse(KEY);

        assertThat(result).isEmpty();
    }

    @Test
    void getResponse_lockedSentinel_returnsLocked() {
        when(valueOperations.get(PREFIXED_KEY)).thenReturn("LOCKED");

        Optional<IdempotencyLookupResult> result = idempotencyService.getResponse(KEY);

        assertThat(result).contains(new IdempotencyLookupResult.Locked());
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
    void releaseLock_existingKey_deletesPrefixedKey() {
        idempotencyService.releaseLock(KEY);

        verify(redisTemplate).delete(PREFIXED_KEY);
    }
}
