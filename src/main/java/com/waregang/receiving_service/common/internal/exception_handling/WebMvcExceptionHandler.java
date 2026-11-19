package com.waregang.receiving_service.common.internal.exception_handling;


import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.khinya.exceptionhandling.mvc.DefaultWebMvcExceptionHandler;
import com.waregang.receiving_service.common.internal.idempotency.IdempotencyKeyConflictException;
import com.waregang.receiving_service.common.internal.idempotency.MissingIdempotencyHeaderException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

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
}
