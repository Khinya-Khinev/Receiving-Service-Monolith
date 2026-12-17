package com.waregang.receivingservice.aichat.internal.application;

public record IngestMarkdownResult(
        String filename,
        int chunksStored,
        String documentHash
) {}
