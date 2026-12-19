package com.waregang.receivingservice.aichat.internal.application.dto;

public record IngestMarkdownResult(
        String filename,
        int chunksStored,
        String documentHash
) {}
