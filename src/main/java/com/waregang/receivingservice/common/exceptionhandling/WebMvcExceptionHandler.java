package com.waregang.receivingservice.common.exceptionhandling;


import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.khinya.exceptionhandling.mvc.DefaultWebMvcExceptionHandler;
import com.waregang.receivingservice.idempotency.IdempotencyKeyConflictException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@Slf4j
@ControllerAdvice
public class WebMvcExceptionHandler extends DefaultWebMvcExceptionHandler {

    @ExceptionHandler(MissingIdempotencyHeaderException.class)
    public ProblemDetail handleMissingIdempotencyHeader(MissingIdempotencyHeaderException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.BAD_REQUEST,
                    "idempotency.missing-key",
                    "Missing idempotency Key")
                .detail(exc.getMessage()).build();
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ProblemDetail handleIdempotencyKeyConflict(IdempotencyKeyConflictException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.CONFLICT,
                    "idempotency.key-conflict",
                    "Idempotency key conflict")
                .detail(exc.getMessage()).build();
    }

    @ExceptionHandler(RedisConnectionFailureException.class)
    public ProblemDetail handleRedisUnavailable(RedisConnectionFailureException exc) {
        log.error("Redis connection failure", exc);
        return ProblemDetailResponse
                .of(HttpStatus.SERVICE_UNAVAILABLE,
                    "service.redis-unavailable",
                    "Service temporarily unavailable")
                .detail("Cache/session store is temporarily unavailable").build();
    }
}
