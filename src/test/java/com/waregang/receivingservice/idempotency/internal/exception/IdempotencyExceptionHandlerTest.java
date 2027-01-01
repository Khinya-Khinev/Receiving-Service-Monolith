package com.waregang.receivingservice.idempotency.internal.exception;

import com.waregang.receivingservice.idempotency.AlreadyProcessedException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyExceptionHandlerTest {

    private final IdempotencyExceptionHandler handler = new IdempotencyExceptionHandler();

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void handlers_withRussianAndEnglishLocales_returnLocalizedTitles() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
        handler.setMessageSource(messageSource);

        LocaleContextHolder.setLocale(Locale.ENGLISH);
        ProblemDetail missingEn = handler.handleMissingIdempotencyHeader(
                new MissingIdempotencyHeaderException("missing"));
        ProblemDetail dupEn = handler.handleAlreadyProcessed(
                new AlreadyProcessedException("duplicate"));

        assertThat(missingEn.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
        assertThat(missingEn.getTitle()).isEqualTo("Missing idempotency key");
        assertThat(dupEn.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
        assertThat(dupEn.getTitle()).isEqualTo("Operation already processed");

        LocaleContextHolder.setLocale(Locale.of("ru"));
        ProblemDetail missingRu = handler.handleMissingIdempotencyHeader(
                new MissingIdempotencyHeaderException("missing"));
        ProblemDetail dupRu = handler.handleAlreadyProcessed(
                new AlreadyProcessedException("duplicate"));

        assertThat(missingRu.getTitle()).isEqualTo("Отсутствует ключ идемпотентности");
        assertThat(dupRu.getTitle()).isEqualTo("Операция уже обработана");
    }
}
