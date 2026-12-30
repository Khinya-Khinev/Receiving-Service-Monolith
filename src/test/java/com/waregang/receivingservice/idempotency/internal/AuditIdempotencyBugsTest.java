package com.waregang.receivingservice.idempotency.internal;

import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.ContentCachingResponseWrapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Reproduction/verification tests for audit findings C-4, M-9, M-10, M-11, and M-12 in {@code idempotency}.
 */
class AuditIdempotencyBugsTest {

    private static final String HEADER = "X-Idempotency-Key";
    private static final String KEY_ATTR = "idempotencyKey";
    private static final String LOCK_TOKEN_ATTR = "idempotencyLockToken";

    // C-4: releaseLock must NOT delete a lock acquired by a newer request after TTL expiry.
    @Test
    void releaseLock_afterLockExpiredAndReacquired_preservesNewOwnersLock() {
        Map<String, String> store = new ConcurrentHashMap<>();
        IdempotencyService service = new IdempotencyService(inMemoryRedisTemplate(store), JsonMapper.builder().build());

        String firstToken = service.acquireLock("slow-key").orElseThrow();
        store.clear();
        assertThat(service.acquireLock("slow-key")).isPresent();

        assertThat(service.releaseLock("slow-key", firstToken)).isFalse();

        assertThat(service.getResponse("slow-key"))
                .as("C-4: stale request must not delete lock owned by a newer request")
                .containsInstanceOf(IdempotencyLookupResult.Locked.class);
    }

    // C-4: storeResponse must NOT overwrite a lock acquired by a newer request after TTL expiry.
    @Test
    void storeResponse_afterLockExpiredAndReacquired_doesNotOverwriteNewOwnersLock() {
        Map<String, String> store = new ConcurrentHashMap<>();
        IdempotencyService service = new IdempotencyService(inMemoryRedisTemplate(store), JsonMapper.builder().build());

        String firstToken = service.acquireLock("slow-key-2").orElseThrow();
        store.clear();
        assertThat(service.acquireLock("slow-key-2")).isPresent();

        boolean stored = service.storeResponse(
                "slow-key-2", firstToken, new CachedIdempotencyResponse(200, "application/json", "{\"stale\":true}"));

        assertThat(stored).isFalse();
        assertThat(service.getResponse("slow-key-2"))
                .as("C-4: stale request must not overwrite active lock with its response")
                .containsInstanceOf(IdempotencyLookupResult.Locked.class);
    }

    // M-9: Writing UTF-8 JSON bytes to OutputStream without explicit setCharacterEncoding corrupts Cyrillic in Tomcat default ISO-8859-1.
    @Test
    void afterCompletion_utf8CyrillicBytesWithoutExplicitCharset_preservesCyrillicText() throws Exception {
        IdempotencyService idempotencyService = mock(IdempotencyService.class);
        IdempotencyInterceptor interceptor = new IdempotencyInterceptor(idempotencyService);

        MockHttpServletRequest request = postWithKey("cyrillic-key");
        request.setAttribute(KEY_ATTR, "cyrillic-key");
        request.setAttribute(LOCK_TOKEN_ATTR, "LOCKED:tok");
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        rawResponse.setCharacterEncoding(StandardCharsets.ISO_8859_1.name());
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(200);
        wrapper.setContentType("application/json");
        String json = "{\"message\":\"Приёмка завершена\"}";
        wrapper.getOutputStream().write(json.getBytes(StandardCharsets.UTF_8));
        HandlerMethod handler = mock(HandlerMethod.class);

        var captor = org.mockito.ArgumentCaptor.forClass(CachedIdempotencyResponse.class);
        interceptor.afterCompletion(request, wrapper, handler, null);

        org.mockito.Mockito.verify(idempotencyService)
                .storeResponse(org.mockito.ArgumentMatchers.eq("cyrillic-key"), org.mockito.ArgumentMatchers.eq("LOCKED:tok"), captor.capture());
        assertThat(captor.getValue().body())
                .as("M-9: cached body must preserve UTF-8 Cyrillic characters without ISO-8859-1 mojibake")
                .isEqualTo(json);
    }

    // M-10: Overlong or CRLF-injected X-Idempotency-Key must be rejected with 400 / validation exception.
    @Test
    void preHandle_crlfOrOversizedKey_isRejected() {
        IdempotencyService idempotencyService = mock(IdempotencyService.class);
        IdempotencyInterceptor interceptor = new IdempotencyInterceptor(idempotencyService);
        MockHttpServletRequest request = postWithKey("bad-key\r\nInjected: true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .as("M-10: CRLF characters in X-Idempotency-Key must be rejected")
                .isInstanceOfAny(IllegalArgumentException.class, MissingIdempotencyHeaderException.class);
    }

    // M-11: Redis failure during afterCompletion after a committed 2xx response must not throw out of the request.
    @Test
    void afterCompletion_redisFailureOnStoreResponse_doesNotPropagateException() {
        IdempotencyService idempotencyService = mock(IdempotencyService.class);
        doThrow(new RedisConnectionFailureException("Redis down"))
                .when(idempotencyService).storeResponse(anyString(), anyString(), any(CachedIdempotencyResponse.class));
        IdempotencyInterceptor interceptor = new IdempotencyInterceptor(idempotencyService);

        MockHttpServletRequest request = postWithKey("redis-err-key");
        request.setAttribute(KEY_ATTR, "redis-err-key");
        request.setAttribute(LOCK_TOKEN_ATTR, "LOCKED:tok");
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(201);
        HandlerMethod handler = mock(HandlerMethod.class);

        assertThatCode(() -> interceptor.afterCompletion(request, wrapper, handler, null))
                .as("M-11: Redis failure after committed 2xx must be handled gracefully")
                .doesNotThrowAnyException();
    }

    // M-12: Replayed response should advertise X-Idempotency-Replayed: true.
    @Test
    void preHandle_cachedHit_setsReplayedHeader() throws Exception {
        IdempotencyService idempotencyService = mock(IdempotencyService.class);
        IdempotencyInterceptor interceptor = new IdempotencyInterceptor(idempotencyService);

        MockHttpServletRequest request = postWithKey("replay-key");
        String scopedKey = IdempotencyInterceptor.scopeKey(request, "replay-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        CachedIdempotencyResponse cached = new CachedIdempotencyResponse(201, "application/json", "{\"id\":\"1\"}");
        when(idempotencyService.getResponse(scopedKey)).thenReturn(Optional.of(new IdempotencyLookupResult.Hit(cached)));

        interceptor.preHandle(request, response, handler);

        assertThat(response.getHeader("X-Idempotency-Replayed"))
                .as("M-12: replayed idempotent responses should expose X-Idempotency-Replayed: true")
                .isEqualTo("true");
    }

    // M-12: If R1 commits its cached response between getResponse (miss) and acquireLock (empty), R2 should replay the hit instead of throwing 409.
    @Test
    void preHandle_cacheHitAppearsBeforeTryLock_replaysHitInsteadOf409() throws Exception {
        IdempotencyService idempotencyService = mock(IdempotencyService.class);
        IdempotencyInterceptor interceptor = new IdempotencyInterceptor(idempotencyService);

        MockHttpServletRequest request = postWithKey("race-key");
        String scopedKey = IdempotencyInterceptor.scopeKey(request, "race-key");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        CachedIdempotencyResponse cached = new CachedIdempotencyResponse(201, "application/json", "{\"id\":\"ok\"}");
        when(idempotencyService.getResponse(scopedKey))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new IdempotencyLookupResult.Hit(cached)));
        when(idempotencyService.acquireLock(scopedKey)).thenReturn(Optional.empty());

        boolean proceed = interceptor.preHandle(request, response, handler);

        assertThat(proceed).isFalse();
        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getContentAsString()).isEqualTo("{\"id\":\"ok\"}");
    }

    private static MockHttpServletRequest postWithKey(String key) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(HEADER, key);
        return request;
    }

    @SuppressWarnings("unchecked")
    private static StringRedisTemplate inMemoryRedisTemplate(Map<String, String> store) {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(inv -> store.putIfAbsent(inv.getArgument(0), inv.getArgument(1)) == null);
        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(valueOps).set(anyString(), anyString(), any(Duration.class));
        when(valueOps.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0)));
        when(redisTemplate.delete(anyString())).thenAnswer(inv -> store.remove(inv.getArgument(0)) != null);
        when(redisTemplate.execute(any(RedisScript.class), any(List.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    RedisScript<Long> script = inv.getArgument(0);
                    List<String> keys = inv.getArgument(1);
                    String key = keys.getFirst();
                    String expectedToken = (String) inv.getArgument(2);
                    if (!Objects.equals(store.get(key), expectedToken)) {
                        return 0L;
                    }
                    if (script.getScriptAsString().contains("del")) {
                        store.remove(key);
                        return 1L;
                    }
                    String newValue = (String) inv.getArgument(3);
                    store.put(key, newValue);
                    return 1L;
                });
        return redisTemplate;
    }
}
