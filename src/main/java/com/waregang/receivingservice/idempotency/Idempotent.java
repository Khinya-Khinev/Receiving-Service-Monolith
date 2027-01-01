package com.waregang.receivingservice.idempotency;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@code @Transactional} service method as idempotent within the current HTTP request.
 *
 * <p>Requires the caller to provide {@code X-Idempotency-Key}. The key is claimed atomically inside
 * the active database transaction; duplicate keys fail with {@link AlreadyProcessedException},
 * and rolled-back transactions release the key automatically.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {
}
