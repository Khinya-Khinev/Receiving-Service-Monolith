package com.waregang.receivingservice.idempotency.internal;

import com.waregang.receivingservice.idempotency.IdempotencyKeyConflictException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyInterceptorTest {

    private static final String HEADER = "X-Idempotency-Key";
    private static final String KEY_ATTR = "idempotencyKey";
    private static final String LOCK_TOKEN_ATTR = "idempotencyLockToken";
    private static final String LOCK_TOKEN = "LOCKED:token-1";
    private static final String KEY = "key-abc";
    private static final String SCOPED_KEY = IdempotencyInterceptor.scopeKey(postWithKey(KEY), KEY);

    @Mock private IdempotencyService idempotencyService;
    @InjectMocks private IdempotencyInterceptor interceptor;

    @Test
    void preHandle_nonHandlerMethod_returnsTrueWithoutIdempotencyCheck() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean proceed = interceptor.preHandle(request, response, new Object());

        assertThat(proceed).isTrue();
        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_getRequest_returnsTrueWithoutIdempotencyCheck() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/test");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);

        boolean proceed = interceptor.preHandle(request, response, handler);

        assertThat(proceed).isTrue();
        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_errorDispatch_returnsTrueWithoutIdempotencyCheck() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/error");
        request.setDispatcherType(DispatcherType.ERROR);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);

        boolean proceed = interceptor.preHandle(request, response, handler);

        assertThat(proceed).isTrue();
        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_missingHeader_throwsMissingIdempotencyHeaderException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(MissingIdempotencyHeaderException.class);
        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_blankHeader_throwsMissingIdempotencyHeaderException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(HEADER, "   ");
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(MissingIdempotencyHeaderException.class);
        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_lockedKey_throwsIdempotencyKeyConflictException() {
        MockHttpServletRequest request = postWithKey(KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        when(idempotencyService.getResponse(SCOPED_KEY)).thenReturn(Optional.of(new IdempotencyLookupResult.Locked()));

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(IdempotencyKeyConflictException.class);
        verify(idempotencyService, never()).acquireLock(SCOPED_KEY);
    }

    @Test
    void preHandle_cachedJsonHit_replaysOriginalStatusContentTypeAndBody() throws Exception {
        MockHttpServletRequest request = postWithKey(KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        CachedIdempotencyResponse cached = new CachedIdempotencyResponse(201, "application/json", "{\"id\":\"123\"}");
        when(idempotencyService.getResponse(SCOPED_KEY)).thenReturn(Optional.of(new IdempotencyLookupResult.Hit(cached)));

        boolean proceed = interceptor.preHandle(request, response, handler);

        assertThat(proceed).isFalse();
        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getContentAsString()).isEqualTo("{\"id\":\"123\"}");
    }

    @Test
    void preHandle_cachedVoidHit_replaysOriginalStatusWithEmptyBody() throws Exception {
        MockHttpServletRequest request = postWithKey(KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        CachedIdempotencyResponse cached = new CachedIdempotencyResponse(204, null, "");
        when(idempotencyService.getResponse(SCOPED_KEY)).thenReturn(Optional.of(new IdempotencyLookupResult.Hit(cached)));

        boolean proceed = interceptor.preHandle(request, response, handler);

        assertThat(proceed).isFalse();
        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(response.getContentAsString()).isEmpty();
    }

    @Test
    void preHandle_acquireLockFails_throwsIdempotencyKeyConflictException() {
        MockHttpServletRequest request = postWithKey(KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        when(idempotencyService.getResponse(SCOPED_KEY)).thenReturn(Optional.empty());
        when(idempotencyService.acquireLock(SCOPED_KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void preHandle_cacheMissAndLockAcquired_setsAttributesAndReturnsTrue() throws Exception {
        MockHttpServletRequest request = postWithKey(KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        when(idempotencyService.getResponse(SCOPED_KEY)).thenReturn(Optional.empty());
        when(idempotencyService.acquireLock(SCOPED_KEY)).thenReturn(Optional.of(LOCK_TOKEN));

        boolean proceed = interceptor.preHandle(request, response, handler);

        assertThat(proceed).isTrue();
        assertThat(request.getAttribute(KEY_ATTR)).isEqualTo(SCOPED_KEY);
        assertThat(request.getAttribute(LOCK_TOKEN_ATTR)).isEqualTo(LOCK_TOKEN);
    }

    @Test
    void afterCompletion_void204Success_storesStatusAndEmptyBody() {
        MockHttpServletRequest request = postWithKey(KEY);
        request.setAttribute(KEY_ATTR, KEY);
        request.setAttribute(LOCK_TOKEN_ATTR, LOCK_TOKEN);
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(204);
        HandlerMethod handler = mock(HandlerMethod.class);

        interceptor.afterCompletion(request, wrapper, handler, null);

        verify(idempotencyService).storeResponse(KEY, LOCK_TOKEN, new CachedIdempotencyResponse(204, null, ""));
    }

    @Test
    void afterCompletion_created201JsonSuccess_storesStatusContentTypeAndBody() throws Exception {
        MockHttpServletRequest request = postWithKey(KEY);
        request.setAttribute(KEY_ATTR, KEY);
        request.setAttribute(LOCK_TOKEN_ATTR, LOCK_TOKEN);
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(201);
        wrapper.setContentType("application/json");
        wrapper.setCharacterEncoding(StandardCharsets.UTF_8.name());
        wrapper.getWriter().write("{\"asnId\":\"abc\"}");
        HandlerMethod handler = mock(HandlerMethod.class);

        interceptor.afterCompletion(request, wrapper, handler, null);

        verify(idempotencyService).storeResponse(
                KEY,
                LOCK_TOKEN,
                new CachedIdempotencyResponse(201, "application/json;charset=UTF-8", "{\"asnId\":\"abc\"}")
        );
    }

    @Test
    void afterCompletion_unhandledException_releasesLockInsteadOfCaching() {
        MockHttpServletRequest request = postWithKey(KEY);
        request.setAttribute(KEY_ATTR, KEY);
        request.setAttribute(LOCK_TOKEN_ATTR, LOCK_TOKEN);
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(200);
        HandlerMethod handler = mock(HandlerMethod.class);

        interceptor.afterCompletion(request, wrapper, handler, new RuntimeException("boom"));

        verify(idempotencyService).releaseLock(KEY, LOCK_TOKEN);
        verify(idempotencyService, never()).storeResponse(any(), any(), any());
    }

    @Test
    void afterCompletion_clientErrorStatus_releasesLockInsteadOfCachingProblemDetail() throws Exception {
        MockHttpServletRequest request = postWithKey(KEY);
        request.setAttribute(KEY_ATTR, KEY);
        request.setAttribute(LOCK_TOKEN_ATTR, LOCK_TOKEN);
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(409);
        wrapper.setContentType("application/problem+json");
        wrapper.getWriter().write("{\"status\":409}");
        HandlerMethod handler = mock(HandlerMethod.class);

        interceptor.afterCompletion(request, wrapper, handler, null);

        verify(idempotencyService).releaseLock(KEY, LOCK_TOKEN);
        verify(idempotencyService, never()).storeResponse(any(), any(), any());
    }

    @Test
    void afterCompletion_noKeyAttribute_doesNothing() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        HandlerMethod handler = mock(HandlerMethod.class);

        interceptor.afterCompletion(request, wrapper, handler, null);

        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_oversizedKey_throwsMissingIdempotencyHeaderException() {
        MockHttpServletRequest request = postWithKey("k".repeat(129));
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(MissingIdempotencyHeaderException.class);
        verifyNoInteractions(idempotencyService);
    }

    @Test
    void preHandle_acquireLockFailsAndRaceRecheckStillLocked_throwsConflict() {
        MockHttpServletRequest request = postWithKey(KEY);
        MockHttpServletResponse response = new MockHttpServletResponse();
        HandlerMethod handler = mock(HandlerMethod.class);
        when(idempotencyService.getResponse(SCOPED_KEY))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new IdempotencyLookupResult.Locked()));
        when(idempotencyService.acquireLock(SCOPED_KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(IdempotencyKeyConflictException.class);
    }

    @Test
    void afterCompletion_responseExceedsMaxCacheSize_releasesLockWithoutCaching() throws Exception {
        MockHttpServletRequest request = postWithKey(KEY);
        request.setAttribute(KEY_ATTR, KEY);
        request.setAttribute(LOCK_TOKEN_ATTR, LOCK_TOKEN);
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(200);
        wrapper.setContentType("application/json; charset=");
        wrapper.getOutputStream().write(new byte[1024 * 1024 + 1]);
        HandlerMethod handler = mock(HandlerMethod.class);

        interceptor.afterCompletion(request, wrapper, handler, null);

        verify(idempotencyService).releaseLock(KEY, LOCK_TOKEN);
        verify(idempotencyService, never()).storeResponse(any(), any(), any());
    }

    @Test
    void afterCompletion_releaseLockThrows_swallowsException() {
        MockHttpServletRequest request = postWithKey(KEY);
        request.setAttribute(KEY_ATTR, KEY);
        request.setAttribute(LOCK_TOKEN_ATTR, LOCK_TOKEN);
        MockHttpServletResponse rawResponse = new MockHttpServletResponse();
        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(rawResponse);
        wrapper.setStatus(500);
        HandlerMethod handler = mock(HandlerMethod.class);
        doThrow(new RuntimeException("redis down")).when(idempotencyService).releaseLock(KEY, LOCK_TOKEN);

        assertThatCode(() -> interceptor.afterCompletion(request, wrapper, handler, null))
                .doesNotThrowAnyException();
    }

    @Test
    void scopeKey_nullMethodAndUri_usesFallbacks() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod(null);
        request.setRequestURI(null);

        String scoped = IdempotencyInterceptor.scopeKey(request, KEY);

        assertThat(scoped).contains(":UNKNOWN:");
    }

    private static MockHttpServletRequest postWithKey(String key) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(HEADER, key);
        return request;
    }
}
