package com.waregang.receivingservice.idempotency.internal.aop;

import com.waregang.receivingservice.idempotency.AlreadyProcessedException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import com.waregang.receivingservice.idempotency.internal.infrastructure.IdempotencyKeysRepository;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyAspectTest {

    @Mock private IdempotencyContext context;
    @Mock private IdempotencyKeysRepository keysRepository;
    @Mock private ProceedingJoinPoint pjp;
    @InjectMocks private IdempotencyAspect aspect;

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void around_withoutActiveTransaction_throwsIllegalStateException() {
        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active transaction");
        verifyNoInteractions(keysRepository, pjp);
    }

    @Test
    void around_outsideHttpRequest_proceedsWithoutClaimingKey() throws Throwable {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        when(pjp.proceed()).thenReturn("ok");

        Object result = aspect.around(pjp);

        assertThat(result).isEqualTo("ok");
        verifyNoInteractions(keysRepository, context);
    }

    @Test
    void around_inactiveContextInMockRequest_proceedsWithoutClaimingKey() throws Throwable {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        bindHttpRequest();
        when(context.isActive()).thenReturn(false);
        when(pjp.proceed()).thenReturn("ok");

        Object result = aspect.around(pjp);

        assertThat(result).isEqualTo("ok");
        verifyNoInteractions(keysRepository);
    }

    @Test
    void around_missingKeyInHttpRequest_throwsMissingIdempotencyHeaderException() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        bindHttpRequest();
        when(context.isActive()).thenReturn(true);
        when(context.key()).thenReturn(null);

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(MissingIdempotencyHeaderException.class);
        verifyNoInteractions(keysRepository, pjp);
    }

    @Test
    void around_missingUserIdInHttpRequest_throwsIllegalStateException() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        bindHttpRequest();
        when(context.isActive()).thenReturn(true);
        when(context.key()).thenReturn("idem-1");
        when(context.userId()).thenReturn(null);

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Authenticated user");
        verifyNoInteractions(keysRepository, pjp);
    }

    @Test
    void around_firstRequestClaimsKey_proceeds() throws Throwable {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        bindHttpRequest();
        when(context.isActive()).thenReturn(true);
        when(context.key()).thenReturn("idem-1");
        when(context.userId()).thenReturn("user-1");
        when(keysRepository.claim("user-1", "idem-1")).thenReturn(true);
        when(pjp.proceed()).thenReturn("created");

        Object result = aspect.around(pjp);

        assertThat(result).isEqualTo("created");
        verify(keysRepository).claim("user-1", "idem-1");
        verify(pjp).proceed();
    }

    @Test
    void around_duplicateKey_throwsAlreadyProcessedException() throws Throwable {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        bindHttpRequest();
        when(context.isActive()).thenReturn(true);
        when(context.key()).thenReturn("idem-1");
        when(context.userId()).thenReturn("user-1");
        when(keysRepository.claim("user-1", "idem-1")).thenReturn(false);

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(AlreadyProcessedException.class);
        verify(pjp, never()).proceed();
    }

    @Test
    void around_databaseFailure_propagatesWithoutConvertingToAlreadyProcessed() throws Throwable {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        bindHttpRequest();
        when(context.isActive()).thenReturn(true);
        when(context.key()).thenReturn("idem-1");
        when(context.userId()).thenReturn("user-1");
        when(keysRepository.claim("user-1", "idem-1"))
                .thenThrow(new DataAccessResourceFailureException("PostgreSQL is down"));

        assertThatThrownBy(() -> aspect.around(pjp))
                .isInstanceOf(DataAccessResourceFailureException.class)
                .hasMessageContaining("PostgreSQL is down");
        verify(pjp, never()).proceed();
    }

    private static void bindHttpRequest() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }
}
