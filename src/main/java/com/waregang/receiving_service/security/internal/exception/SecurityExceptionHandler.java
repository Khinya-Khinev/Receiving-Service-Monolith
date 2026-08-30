package com.waregang.receiving_service.security.internal.exception;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import com.khinya.exceptionhandling.security.DefaultSecurityExceptionHandler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice
public class SecurityExceptionHandler extends DefaultSecurityExceptionHandler {

    @ExceptionHandler(TokenExpiredException.class)
    ProblemDetail handleTokenExpiredException(TokenExpiredException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.UNAUTHORIZED,
                    "security.token-expired",
                    "Your token expired")
                .detail(exc.getReason())
                .build();
    }

}
