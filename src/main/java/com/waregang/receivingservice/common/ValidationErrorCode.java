package com.waregang.receivingservice.common;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ValidationErrorCode implements ErrorCode {
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "validation.invalid_date_range"),
    INVALID_SORT_PROPERTY(HttpStatus.BAD_REQUEST, "validation.invalid_sort_field"),
    INVALID_CURSOR(HttpStatus.BAD_REQUEST, "validation.invalid_cursor");

    private final HttpStatus httpStatus;
    private final String code;
}
