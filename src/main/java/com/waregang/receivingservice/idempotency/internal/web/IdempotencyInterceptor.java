package com.waregang.receivingservice.idempotency.internal.web;

import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import com.waregang.receivingservice.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Extracts {@code X-Idempotency-Key} and the authenticated user identifier into the
 * request-scoped {@link IdempotencyContext}. Enforcement happens in
 * {@link com.waregang.receivingservice.idempotency.internal.aop.IdempotencyAspect}
 * inside the active database transaction of {@code @Idempotent} service methods.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyInterceptor implements HandlerInterceptor {

    public static final String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";
    private static final int MAX_KEY_LENGTH = 36;

    private final IdempotencyContext ctx;

    @Override
    public boolean preHandle(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull Object handler
    ) {
        ctx.markActive();

        String rawKey = request.getHeader(IDEMPOTENCY_KEY_HEADER);
        if (rawKey == null || rawKey.isBlank()) {
            return true;
        }

        String key = rawKey.trim();
        if (key.length() > MAX_KEY_LENGTH) {
            log.warn("Rejected invalid idempotency key header");
            throw new MissingIdempotencyHeaderException(
                    "Idempotency key must be at most " + MAX_KEY_LENGTH + " characters."
            );
        }

        String userId = resolveUserId();
        if (userId != null) {
            ctx.set(userId, key);
        }
        return true;
    }

    private static String resolveUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        if (auth.getPrincipal() instanceof UserPrincipal principal) {
            return principal.id().toString();
        }
        String name = auth.getName();
        return (name == null || name.isBlank()) ? null : name;
    }
}
