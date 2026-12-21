package com.waregang.receivingservice.aichat.internal.domain;

import com.khinya.exceptionhandling.application.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AiChatErrorCode implements ErrorCode {

    EMPTY_DOCUMENT_CONTENT(HttpStatus.BAD_REQUEST, "ai-chat.empty-document-content"),
    EMPTY_MODEL_RESPONSE(HttpStatus.BAD_GATEWAY, "ai-chat.empty-model-response");

    private final HttpStatus httpStatus;
    private final String code;
}
