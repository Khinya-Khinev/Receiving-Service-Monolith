package com.waregang.receivingservice.idempotency.internal;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;

/**
 * Outermost servlet filter that buffers {@code POST} response bodies so
 * {@link IdempotencyInterceptor#afterCompletion} can snapshot and cache them in Redis.
 *
 * <p>Extends {@link OncePerRequestFilter} instead of raw {@code Filter} so container
 * {@code FORWARD}/{@code INCLUDE}/{@code ERROR} dispatches do not double-wrap the response,
 * and non-{@code POST} requests stream directly without buffering in memory.
 */
public class CachingFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain chain
    ) throws ServletException, IOException {
        if (response instanceof ContentCachingResponseWrapper) {
            chain.doFilter(request, response);
            return;
        }

        // Wrap non-multipart POST request bodies (bounded) so preHandle can hash payload without consuming stream.
        HttpServletRequest requestToPass = CachedBodyHttpServletRequest.wrapIfEligible(request);

        // Buffers status/headers/body in memory until copyBodyToResponse() flushes them to the real client response.
        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);

        try {
            chain.doFilter(requestToPass, responseWrapper);
        } finally {
            // Always flush buffered bytes/headers/status back to the underlying HttpServletResponse,
            // both after normal controller execution and after cache-hit short-circuits in preHandle.
            responseWrapper.copyBodyToResponse();
        }
    }
}
