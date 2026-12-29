package com.waregang.receivingservice.common.dataintegrityexceptions;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum DatabaseErrorCode implements ErrorCode {
    CONSTRAINT_VIOLATION(HttpStatus.CONFLICT, "database.constraint-violation"),
    OPTIMISTIC_LOCK_CONFLICT(HttpStatus.CONFLICT, "database.optimistic-lock-conflict"),
    PESSIMISTIC_LOCK_CONFLICT(HttpStatus.CONFLICT, "database.pessimistic-lock-conflict");

    private final HttpStatus httpStatus;
    private final String code;
}
