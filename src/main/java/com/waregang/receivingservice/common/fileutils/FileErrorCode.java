package com.waregang.receivingservice.common.fileutils;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum FileErrorCode implements ErrorCode {

    EMPTY_FILE(HttpStatus.BAD_REQUEST, "file.empty"),
    UNSUPPORTED_FILE_TYPE(HttpStatus.BAD_REQUEST, "file.unsupported-type"),
    FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "file.too-large"),
    FILE_READ_FAILED(HttpStatus.BAD_REQUEST, "file.read-failed");

    private final HttpStatus httpStatus;
    private final String code;
}
