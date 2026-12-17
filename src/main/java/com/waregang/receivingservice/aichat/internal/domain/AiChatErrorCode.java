package com.waregang.receivingservice.aichat.internal.domain;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AiChatErrorCode implements ErrorCode {

    EMPTY_FILE(HttpStatus.BAD_REQUEST, "ai-chat.empty-file"),
    UNSUPPORTED_FILE_TYPE(HttpStatus.BAD_REQUEST, "ai-chat.unsupported-file-type"),
    FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "ai-chat.file-too-large"),
    EMPTY_DOCUMENT_CONTENT(HttpStatus.BAD_REQUEST, "ai-chat.empty-document-content"),
    FILE_READ_FAILED(HttpStatus.BAD_REQUEST, "ai-chat.file-read-failed");

    private final HttpStatus httpStatus;
    private final String code;
}
