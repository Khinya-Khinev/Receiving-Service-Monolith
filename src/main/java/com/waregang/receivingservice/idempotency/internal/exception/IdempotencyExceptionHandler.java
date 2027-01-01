package com.waregang.receivingservice.idempotency.internal.exception;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.waregang.receivingservice.idempotency.AlreadyProcessedException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.MessageSourceAware;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class IdempotencyExceptionHandler implements MessageSourceAware {

    private static final String MISSING_KEY_CODE = "idempotency.missing-key";
    private static final String ALREADY_PROCESSED_CODE = "idempotency.already-processed";

    private @Nullable MessageSource messageSource;

    @Override
    public void setMessageSource(@NonNull MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    @ExceptionHandler(MissingIdempotencyHeaderException.class)
    public ProblemDetail handleMissingIdempotencyHeader(MissingIdempotencyHeaderException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.BAD_REQUEST,
                        MISSING_KEY_CODE,
                        resolveTitle(MISSING_KEY_CODE, "Missing idempotency key"))
                .detail(exc.getMessage()).build();
    }

    @ExceptionHandler(AlreadyProcessedException.class)
    public ProblemDetail handleAlreadyProcessed(AlreadyProcessedException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.CONFLICT,
                        ALREADY_PROCESSED_CODE,
                        resolveTitle(ALREADY_PROCESSED_CODE, "Operation already processed"))
                .detail(exc.getMessage()).build();
    }

    private String resolveTitle(String code, String defaultMessage) {
        return messageSource != null
                ? messageSource.getMessage(code, null, defaultMessage, LocaleContextHolder.getLocale())
                : defaultMessage;
    }
}
