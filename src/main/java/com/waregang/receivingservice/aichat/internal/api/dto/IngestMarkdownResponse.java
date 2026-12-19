package com.waregang.receivingservice.aichat.internal.api.dto;

import com.waregang.receivingservice.aichat.internal.application.dto.IngestMarkdownResult;

public record IngestMarkdownResponse(
        String filename,
        int chunksStored,
        String documentHash
) {

    public static IngestMarkdownResponse from(IngestMarkdownResult result) {
        return new IngestMarkdownResponse(
                result.filename(),
                result.chunksStored(),
                result.documentHash()
        );
    }
}
