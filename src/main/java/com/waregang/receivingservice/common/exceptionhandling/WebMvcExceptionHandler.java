package com.waregang.receivingservice.common.exceptionhandling;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.khinya.exceptionhandling.mvc.DefaultWebMvcExceptionHandler;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceAware;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@Slf4j
@ControllerAdvice
public class WebMvcExceptionHandler extends DefaultWebMvcExceptionHandler implements MessageSourceAware {

    private static final String REDIS_UNAVAILABLE_CODE = "service.redis-unavailable";
    private static final String REDIS_UNAVAILABLE_DEFAULT = "Service temporarily unavailable";

    private @Nullable MessageSource messageSource;

    @Override
    public void setMessageSource(@NonNull MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(RedisConnectionFailureException.class)
    public ProblemDetail handleRedisUnavailable(RedisConnectionFailureException exc) {
        log.error("Redis connection failure", exc);
        String title = messageSource != null
                ? messageSource.getMessage(REDIS_UNAVAILABLE_CODE, null, REDIS_UNAVAILABLE_DEFAULT, LocaleContextHolder.getLocale())
                : REDIS_UNAVAILABLE_DEFAULT;
        return ProblemDetailResponse
                .of(HttpStatus.SERVICE_UNAVAILABLE,
                    REDIS_UNAVAILABLE_CODE,
                    title)
                .detail("Cache/session store is temporarily unavailable").build();
    }
}
