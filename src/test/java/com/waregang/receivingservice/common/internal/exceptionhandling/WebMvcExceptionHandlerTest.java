package com.waregang.receivingservice.common.internal.exceptionhandling;

import com.waregang.receivingservice.common.exceptionhandling.WebMvcExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import static org.assertj.core.api.Assertions.assertThat;

class WebMvcExceptionHandlerTest {

    private final WebMvcExceptionHandler handler = new WebMvcExceptionHandler();

    @Test
    void handleRedisUnavailable_connectionFailure_returns503ProblemDetail() {
        RedisConnectionFailureException ex = new RedisConnectionFailureException("connection refused");

        ProblemDetail problem = handler.handleRedisUnavailable(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
        assertThat(problem.getTitle()).isEqualTo("Service temporarily unavailable");
        assertThat(problem.getDetail()).isEqualTo("Cache/session store is temporarily unavailable");
        assertThat(problem.getProperties()).containsEntry("error_code", "service.redis-unavailable");
    }
}
