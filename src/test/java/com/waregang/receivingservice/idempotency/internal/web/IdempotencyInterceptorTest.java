package com.waregang.receivingservice.idempotency.internal.web;

import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.testutils.mothers.UserPrincipalMother;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotencyInterceptorTest {

    private final IdempotencyContext context = new IdempotencyContext();
    private final IdempotencyInterceptor interceptor = new IdempotencyInterceptor(context);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void preHandle_missingHeader_returnsTrueWithoutPopulatingContext() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");

        boolean proceed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(proceed).isTrue();
        assertThat(context.isActive()).isTrue();
        assertThat(context.key()).isNull();
        assertThat(context.userId()).isNull();
    }

    @Test
    void preHandle_blankHeader_returnsTrueWithoutPopulatingContext() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(IdempotencyInterceptor.IDEMPOTENCY_KEY_HEADER, "   ");

        boolean proceed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(proceed).isTrue();
        assertThat(context.key()).isNull();
        assertThat(context.userId()).isNull();
    }

    @Test
    void preHandle_validHeaderAndUserPrincipal_setsUserIdAndTrimmedKey() {
        UserPrincipal principal = UserPrincipalMother.manager("WH-001");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.authorities())
        );
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(IdempotencyInterceptor.IDEMPOTENCY_KEY_HEADER, "  key-123  ");

        boolean proceed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(proceed).isTrue();
        assertThat(context.userId()).isEqualTo(principal.id().toString());
        assertThat(context.key()).isEqualTo("key-123");
    }

    @Test
    void preHandle_validHeaderWithoutAuthentication_leavesContextEmpty() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(IdempotencyInterceptor.IDEMPOTENCY_KEY_HEADER, "key-123");

        boolean proceed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(proceed).isTrue();
        assertThat(context.key()).isNull();
        assertThat(context.userId()).isNull();
    }

    @Test
    void preHandle_oversizedKey_throwsMissingIdempotencyHeaderException() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/test");
        request.addHeader(IdempotencyInterceptor.IDEMPOTENCY_KEY_HEADER, "k".repeat(37));

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()))
                .isInstanceOf(MissingIdempotencyHeaderException.class);
    }
}
