package com.waregang.receivingservice.aichat.internal.api;

import com.waregang.receivingservice.aichat.internal.api.dto.IngestMarkdownResponse;
import com.waregang.receivingservice.aichat.internal.application.dto.IngestMarkdownResult;
import com.waregang.receivingservice.aichat.internal.application.MarkdownIngestionService;
import com.waregang.receivingservice.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "AI Chat", description = "Knowledge base ingestion endpoints")
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/receiving-service/ai-chat/{version}")
public class KnowledgeBaseController {

    private final MarkdownIngestionService markdownIngestionService;

    @Operation(
            summary = "Upload Markdown document to knowledge base",
            description = "Parses a UTF-8 .md/.markdown file, splits it into overlapping token chunks, "
                    + "replaces existing chunks for the same filename, and stores embeddings in pgvector. "
                    + "Requires ADMIN authority and a non-blank X-Idempotency-Key header."
    )
    @PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping(
            path = "/documents",
            version = "2",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<IngestMarkdownResponse> ingestMarkdown(
            @Parameter(description = "Markdown (.md or .markdown) file", required = true)
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal admin
    ) {
        IngestMarkdownResult result = markdownIngestionService.ingest(file, admin);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(IngestMarkdownResponse.from(result));
    }
}
