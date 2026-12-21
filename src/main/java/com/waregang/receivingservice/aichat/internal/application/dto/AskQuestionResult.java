package com.waregang.receivingservice.aichat.internal.application.dto;

import java.util.List;

public record AskQuestionResult(
        String answer,
        List<SourceCitation> sources
) {}
