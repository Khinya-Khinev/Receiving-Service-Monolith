package com.waregang.receiving_service.common.internal.exception_handling;

import com.khinya.exceptionhandling.helpers.ProblemDetailResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@ControllerAdvice
public class JpaExceptionHandler {
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handleObjectOptimisticLockingFailureException(ObjectOptimisticLockingFailureException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.CONFLICT,
                        null,
                        "Data integrity conflict")
                .build();
    }


    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException exc) {
        return ProblemDetailResponse
                .of(HttpStatus.CONFLICT,
                        null,
                        "Data integrity conflict")
                .build();
    }
}
