package com.waregang.receivingservice.idempotency.internal.exception;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.waregang.receivingservice.idempotency.AlreadyProcessedException;
import com.waregang.receivingservice.idempotency.MissingIdempotencyHeaderException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class IdempotencyExceptionHandler {

    @ExceptionHandler(MissingIdempotencyHeaderException.class)
    public ProblemDetail handleMissingIdempotencyHeader(MissingIdempotencyHeaderException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.BAD_REQUEST,
                        "idempotency.missing-key",
                        "Missing idempotency Key")
                .detail(exc.getMessage()).build();
    }

    @ExceptionHandler(AlreadyProcessedException.class)
    public ProblemDetail handleAlreadyProcessed(AlreadyProcessedException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.CONFLICT,
                        "idempotency.already-processed",
                        "Operation already processed")
                .detail(exc.getMessage()).build();
    }
}
