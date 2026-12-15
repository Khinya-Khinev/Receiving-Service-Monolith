package com.waregang.receivingservice.security.internal.domain;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum SecurityErrorCode implements ErrorCode {
    CREDENTIALS_ALREADY_EXISTS(HttpStatus.CONFLICT, "security.credentials-already-exists");

    private final HttpStatus httpStatus;
    private final String code;
}
