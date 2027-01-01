package com.waregang.receivingservice.testutils.security;

import com.waregang.receivingservice.security.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

public final class HttpTestUtils {

    public static final String IDEMPOTENCY_HEADER = "X-Idempotency-Key";

    private HttpTestUtils() {
    }

    public static RequestPostProcessor asUser(UserPrincipal principal) {
        return SecurityMockMvcRequestPostProcessors.authentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.authorities())
        );
    }

    public static String newIdempotencyKey() {
        return UUID.randomUUID().toString();
    }
}
