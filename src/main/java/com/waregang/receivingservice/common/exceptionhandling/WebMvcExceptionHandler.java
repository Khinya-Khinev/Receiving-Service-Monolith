package com.waregang.receivingservice.common.exceptionhandling;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.khinya.exceptionhandling.mvc.DefaultWebMvcExceptionHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@Slf4j
@ControllerAdvice
public class WebMvcExceptionHandler extends DefaultWebMvcExceptionHandler {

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
