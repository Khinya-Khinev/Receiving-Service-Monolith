package com.waregang.receivingservice.idempotency.internal.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * Ensures {@code @Transactional} advice runs before
 * {@link com.waregang.receivingservice.idempotency.internal.aop.IdempotencyAspect} ({@code @Order(200)}),
 * so idempotency key claims participate in the business transaction and roll back on failure.
 */
@Configuration
@EnableTransactionManagement(order = 100)
public class IdempotencyTxConfig {
}
