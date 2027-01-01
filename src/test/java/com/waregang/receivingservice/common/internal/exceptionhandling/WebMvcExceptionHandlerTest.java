package com.waregang.receivingservice.common.internal.exceptionhandling;

import com.waregang.receivingservice.common.exceptionhandling.WebMvcExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class WebMvcExceptionHandlerTest {

    private final WebMvcExceptionHandler handler = new WebMvcExceptionHandler();

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void handleRedisUnavailable_connectionFailure_returns503ProblemDetail() {
        RedisConnectionFailureException ex = new RedisConnectionFailureException("connection refused");

        ProblemDetail problem = handler.handleRedisUnavailable(ex);

        assertThat(problem.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
        assertThat(problem.getTitle()).isEqualTo("Service temporarily unavailable");
        assertThat(problem.getDetail()).isEqualTo("Cache/session store is temporarily unavailable");
        assertThat(problem.getProperties()).containsEntry("error_code", "service.redis-unavailable");
    }

    @Test
    void handleRedisUnavailable_russianLocale_resolvesLocalizedTitle() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
        handler.setMessageSource(messageSource);
        LocaleContextHolder.setLocale(Locale.of("ru"));

        ProblemDetail problem = handler.handleRedisUnavailable(new RedisConnectionFailureException("down"));

        assertThat(problem.getTitle()).isEqualTo("Сервис временно недоступен");
    }
}
