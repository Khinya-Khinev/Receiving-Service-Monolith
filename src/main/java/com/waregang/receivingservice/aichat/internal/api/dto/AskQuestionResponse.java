package com.waregang.receivingservice.aichat.internal.api.dto;

import com.waregang.receivingservice.aichat.internal.application.dto.AskQuestionResult;
import com.waregang.receivingservice.aichat.internal.application.dto.SourceCitation;

import java.util.List;

public record AskQuestionResponse(
        String answer,
        List<SourceCitation> sources
) {

    public static AskQuestionResponse from(AskQuestionResult result) {
        return new AskQuestionResponse(result.answer(), result.sources());
    }
}
