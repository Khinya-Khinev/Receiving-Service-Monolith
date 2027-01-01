package com.waregang.receivingservice.idempotency.internal.aop;

import com.waregang.receivingservice.idempotency.AlreadyProcessedException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import com.waregang.receivingservice.idempotency.internal.infrastructure.IdempotencyKeysRepository;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;

@Slf4j
@Aspect
@Component
@Order(200)
@RequiredArgsConstructor
public class IdempotencyAspect {

    private final IdempotencyContext ctx;
    private final IdempotencyKeysRepository idempotencyKeys;

    @Around("@annotation(com.waregang.receivingservice.idempotency.Idempotent)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("@Idempotent requires an active transaction");
        }

        // Skip when invoked outside a dispatched HTTP request (seeders, listeners, direct IT setup calls).
        if (RequestContextHolder.getRequestAttributes() == null || !ctx.isActive()) {
            return pjp.proceed();
        }

        String key = ctx.key();
        if (key == null || key.isBlank()) {
            throw new MissingIdempotencyHeaderException("Idempotency key header is missing.");
        }

        String userId = ctx.userId();
        if (userId == null || userId.isBlank()) {
            throw new IllegalStateException("Authenticated user is required for @Idempotent operation");
        }

        // Uses ON CONFLICT (user_id, idem_key) DO NOTHING; returns false ONLY on a key conflict.
        // Real database errors (connection loss, timeout, etc.) throw DataAccessException untouched.
        if (!idempotencyKeys.claim(userId, key)) {
            log.info("Duplicate idempotency key rejected for user={}", userId);
            throw new AlreadyProcessedException(
                    "An operation with this idempotency key has already been processed."
            );
        }

        return pjp.proceed();
    }
}
