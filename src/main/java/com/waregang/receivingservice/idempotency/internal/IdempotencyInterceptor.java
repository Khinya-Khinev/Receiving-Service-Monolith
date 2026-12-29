package com.waregang.receivingservice.idempotency.internal;

import com.waregang.receivingservice.idempotency.IdempotencyKeyConflictException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingResponseWrapper;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Enforces {@code X-Idempotency-Key} idempotency for {@code POST} controller endpoints.
 *
 * <h3>Request-to-Response Lifecycle</h3>
 * <ol>
 *   <li><b>Filter wrap ({@link CachingFilter})</b>: Outermost filter wraps {@code POST} responses in
 *       {@link ContentCachingResponseWrapper} before Spring Security's {@code FilterChainProxy}.</li>
 *   <li><b>Security chain</b>: Authenticates, checks CSRF, and may wrap the response again
 *       (e.g., {@code HeaderWriterFilter} / {@code HttpSessionSecurityContextRepository}).</li>
 *   <li><b>{@link #preHandle}</b>:
 *       <ul>
 *         <li>Ignores non-{@code REQUEST} dispatches, non-{@link HandlerMethod} handlers (static/CORS), and non-{@code POST}s (returns {@code true}).</li>
 *         <li>Requires non-blank {@code X-Idempotency-Key} (otherwise throws {@link MissingIdempotencyHeaderException} -> {@code 400}).</li>
 *         <li>Looks up Redis state via {@link IdempotencyService#getResponse}:
 *             {@code Locked} throws {@link IdempotencyKeyConflictException} ({@code 409});
 *             {@code Hit} writes cached status/Content-Type/body and returns {@code false} to skip the controller.</li>
 *         <li>On miss, atomically acquires {@code "LOCKED"} via {@link IdempotencyService#tryLock}, stores the key in
 *             request attributes, and returns {@code true} so {@code DispatcherServlet} invokes the controller.</li>
 *       </ul>
 *   </li>
 *   <li><b>Controller / {@code @ControllerAdvice}</b>: Executes handler (or resolves exceptions into {@code ProblemDetail}).</li>
 *   <li><b>{@link #afterCompletion}</b>:
 *       <ul>
 *         <li>Unwraps Spring Security response wrappers using {@link WebUtils#getNativeResponse} to reach
 *             {@link ContentCachingResponseWrapper}.</li>
 *         <li>If an unhandled exception occurred or status is not {@code 2xx}, releases the Redis lock so the caller can retry.</li>
 *         <li>On {@code 2xx} (including empty {@code Void} {@code 200}/{@code 201}/{@code 204}), persists
 *             {@link CachedIdempotencyResponse} in Redis.</li>
 *       </ul>
 *   </li>
 *   <li><b>Filter flush ({@link CachingFilter} {@code finally})</b>: Calls {@code copyBodyToResponse()} to write the
 *       buffered response out to the client.</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyInterceptor implements HandlerInterceptor {

    private static final String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";
    private static final String IDEMPOTENCY_KEY_ATTRIBUTE = "idempotencyKey";
    private static final String LOCK_TOKEN_ATTRIBUTE = "idempotencyLockToken";
    private static final String REQUEST_BODY_HASH_ATTRIBUTE = "idempotencyRequestBodyHash";
    private final IdempotencyService idempotencyService;

    @Override
    public boolean preHandle(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler
    ) throws IOException {
        // Only intercept initial REQUEST dispatches targeting @Controller/@RestController methods (HandlerMethod).
        // Static resources, CORS preflight handlers, and /error forwards are bypassed by returning true.
        if (request.getDispatcherType() != DispatcherType.REQUEST
                || !(handler instanceof HandlerMethod)
                || !"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String rawKey = request.getHeader(IDEMPOTENCY_KEY_HEADER);
        if (rawKey == null || rawKey.isBlank()) {
            log.error("Idempotency key header is missing for POST request");
            throw new MissingIdempotencyHeaderException("Idempotency key header is missing.");
        }

        String scopedKey = scopeKey(request, rawKey);
        String requestBodyHash = computeRequestBodyHash(request);

        Optional<IdempotencyLookupResult> existing = idempotencyService.getResponse(scopedKey);
        if (existing.isPresent()) {
            switch (existing.get()) {
                case IdempotencyLookupResult.Locked _ -> {
                    log.error("A request is already being processed with idempotency key: {}", scopedKey);
                    throw new IdempotencyKeyConflictException("A request with this idempotency key is already being processed.");
                }

                case IdempotencyLookupResult.Hit(CachedIdempotencyResponse cached) -> {
                    if (cached.requestBodyHash() != null
                            && requestBodyHash != null
                            && !cached.requestBodyHash().equals(requestBodyHash)) {
                        log.warn("Idempotency key reused with a different request payload: {}", scopedKey);
                        throw new IdempotencyKeyConflictException("Idempotency key was already used with a different request payload.");
                    }
                    log.info("Returning cached response for idempotency key: {}", scopedKey);

                    writeCachedResponse(response, cached);
                    // Returning false tells DispatcherServlet we already handled the response; skip controller & afterCompletion.
                    return false;
                }
            }
        }

        Optional<String> lockToken = idempotencyService.acquireLock(scopedKey);
        if (lockToken.isEmpty()) {
            log.error("A request is already being processed with idempotency key: {}", scopedKey);
            throw new IdempotencyKeyConflictException("A request with this idempotency key is already being processed.");
        }

        request.setAttribute(IDEMPOTENCY_KEY_ATTRIBUTE, scopedKey);
        request.setAttribute(LOCK_TOKEN_ATTRIBUTE, lockToken.get());
        if (requestBodyHash != null) {
            request.setAttribute(REQUEST_BODY_HASH_ATTRIBUTE, requestBodyHash);
        }
        // Returning true tells DispatcherServlet to proceed to the controller method and later call afterCompletion.
        return true;
    }

    @Override
    public void afterCompletion(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler,
            Exception ex
    ) {
        String idempotencyKey = (String) request.getAttribute(IDEMPOTENCY_KEY_ATTRIBUTE);
        String lockToken = (String) request.getAttribute(LOCK_TOKEN_ATTRIBUTE);
        if (idempotencyKey == null || lockToken == null) {
            return;
        }

        int status = response.getStatus();
        // Spring Security filters (HeaderWriterFilter, HttpSessionSecurityContextRepository) wrap the response
        // inside CachingFilter, so unwrap the wrapper chain rather than checking `response instanceof`.
        ContentCachingResponseWrapper cachingResponse =
                WebUtils.getNativeResponse(response, ContentCachingResponseWrapper.class);

        // Note: @ControllerAdvice exception handlers resolve 4xx/5xx into ProblemDetail with ex == null,
        // so check HTTP status as well as `ex != null` to avoid caching error responses or leaving keys locked.
        if (ex != null || status < 200 || status >= 300 || cachingResponse == null) {
            idempotencyService.releaseLock(idempotencyKey, lockToken);
            log.debug("Released idempotency lock for key: {} (status={}, hasException={}, hasCachingWrapper={})",
                    idempotencyKey, status, ex != null, cachingResponse != null);
            return;
        }

        // Snapshot all 2xx responses (including empty Void 200/201/204) before CachingFilter flushes them.
        String responseBody = new String(cachingResponse.getContentAsByteArray(), resolveCharset(response));
        String requestBodyHash = (String) request.getAttribute(REQUEST_BODY_HASH_ATTRIBUTE);
        CachedIdempotencyResponse cached = new CachedIdempotencyResponse(
                status, response.getContentType(), responseBody, requestBodyHash);

        boolean stored = idempotencyService.storeResponse(idempotencyKey, lockToken, cached);
        if (stored) {
            log.info("Cached response for idempotency key: {} (status={})", idempotencyKey, status);
        }
    }

    static String scopeKey(HttpServletRequest request, String rawKey) {
        String principalId = resolvePrincipalId();
        String method = request.getMethod() != null ? request.getMethod().toUpperCase(java.util.Locale.ROOT) : "UNKNOWN";
        String uri = request.getRequestURI() != null ? request.getRequestURI() : "";
        return principalId + ":" + method + ":" + sha256Hex((uri + "\0" + rawKey).getBytes(StandardCharsets.UTF_8));
    }

    private static String resolvePrincipalId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return "anonymous";
        }
        String principalName = auth.getName();
        return principalName != null && !principalName.isBlank()
                ? sha256Hex(principalName.getBytes(StandardCharsets.UTF_8))
                : "anonymous";
    }

    private static @Nullable String computeRequestBodyHash(HttpServletRequest request) {
        CachedBodyHttpServletRequest cachedRequest = WebUtils.getNativeRequest(request, CachedBodyHttpServletRequest.class);
        if (cachedRequest == null) {
            return null;
        }
        return sha256Hex(cachedRequest.getCachedBody());
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private static void writeCachedResponse(
            HttpServletResponse response,
            CachedIdempotencyResponse cached
    ) throws IOException {
        response.setStatus(cached.status());

        if (cached.contentType() != null && !cached.contentType().isBlank()) {
            response.setContentType(cached.contentType());
        }

        // Skip getWriter() for empty Void responses (e.g., 204 No Content).
        if (cached.body() != null && !cached.body().isEmpty()) {
            // Character encoding must be set BEFORE getWriter(), because getWriter() locks the PrintWriter's charset
            // (defaulting to ISO-8859-1 if unset, which corrupts non-ASCII text).
            if (response.getCharacterEncoding() == null) {
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            }
            response.getWriter().write(cached.body());
        }
    }

    private static Charset resolveCharset(HttpServletResponse response) {
        String encoding = response.getCharacterEncoding();
        return encoding != null && !encoding.isBlank() ? Charset.forName(encoding) : StandardCharsets.UTF_8;
    }
}