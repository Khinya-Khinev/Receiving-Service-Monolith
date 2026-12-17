package com.waregang.receivingservice.aichat.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.utils.MarkdownDocumentParser;
import com.waregang.receivingservice.aichat.internal.config.AiChatProperties;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Validates uploaded Markdown files, parses sections, splits them into overlapping
 * token chunks, replaces prior chunks for the same {@code source}, and persists
 * embeddings in {@link VectorStore}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarkdownIngestionService {

    private static final String FILENAME = "filename";

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".md", ".markdown");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "text/markdown",
            "text/x-markdown",
            "text/plain",
            "application/octet-stream"
    );

    private final MarkdownDocumentParser markdownParser;
    private final TokenTextSplitter tokenTextSplitter;
    private final VectorStore vectorStore;
    private final AiChatProperties ragProperties;

    public IngestMarkdownResult ingest(MultipartFile file, UserPrincipal admin) {
        validateFile(file);

        String filename = sanitizeFilename(file.getOriginalFilename());
        byte[] bytes = readBytes(file);
        String rawMarkdown = decodeUtf8(bytes);

        List<Document> sections = markdownParser.parse(rawMarkdown, filename);
        if (sections.isEmpty()) {
            throw AppException.of(AiChatErrorCode.EMPTY_DOCUMENT_CONTENT)
                    .with(FILENAME, filename);
        }

        List<Document> chunks = tokenTextSplitter.apply(sections).stream()
                .filter(chunk -> chunk.getText() != null && !chunk.getText().isBlank())
                .toList();
        if (chunks.isEmpty()) {
            throw AppException.of(AiChatErrorCode.EMPTY_DOCUMENT_CONTENT)
                    .with(FILENAME, filename);
        }

        String documentHash = sha256Hex(bytes);
        Instant uploadedAt = Instant.now();
        enrichChunkMetadata(chunks, filename, documentHash, admin, uploadedAt);

        vectorStore.delete(new FilterExpressionBuilder().eq("source", filename).build());
        addInBatches(chunks);

        log.info("Ingested markdown document '{}' ({} chunks, hash={})", filename, chunks.size(), documentHash);
        return new IngestMarkdownResult(filename, chunks.size(), documentHash);
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw AppException.of(AiChatErrorCode.EMPTY_FILE);
        }
        if (file.getSize() > ragProperties.upload().maxFileSizeBytes()) {
            throw AppException.of(AiChatErrorCode.FILE_TOO_LARGE)
                    .with("maxFileSizeBytes", ragProperties.upload().maxFileSizeBytes())
                    .with("actualSizeBytes", file.getSize());
        }

        String filename = sanitizeFilename(file.getOriginalFilename());
        if (!hasAllowedExtension(filename)) {
            throw AppException.of(AiChatErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with(FILENAME, filename);
        }

        String contentType = normalizeContentType(file.getContentType());
        if (contentType != null && !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw AppException.of(AiChatErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with("contentType", contentType);
        }
    }

    private void enrichChunkMetadata(
            List<Document> chunks,
            String filename,
            String documentHash,
            UserPrincipal admin,
            Instant uploadedAt
    ) {
        int totalChunks = chunks.size();
        String uploadedBy = admin != null ? admin.id().toString() : "system";
        String uploadedAtIso = uploadedAt.toString();

        for (int i = 0; i < totalChunks; i++) {
            Document chunk = chunks.get(i);
            chunk.getMetadata().put("source", filename);
            chunk.getMetadata().put("chunkIndex", i);
            chunk.getMetadata().put("totalChunks", totalChunks);
            chunk.getMetadata().put("documentHash", documentHash);
            chunk.getMetadata().put("uploadedBy", uploadedBy);
            chunk.getMetadata().put("uploadedAt", uploadedAtIso);
        }
    }

    private void addInBatches(List<Document> chunks) {
        int batchSize = ragProperties.chunking().batchSize();
        for (int start = 0; start < chunks.size(); start += batchSize) {
            int end = Math.min(start + batchSize, chunks.size());
            vectorStore.add(chunks.subList(start, end));
        }
    }

    private static byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException _) {
            throw AppException.of(AiChatErrorCode.FILE_READ_FAILED);
        }
    }

    private static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException _) {
            throw AppException.of(AiChatErrorCode.FILE_READ_FAILED);
        }
    }

    private static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "";
        }
        return Path.of(originalFilename).getFileName().toString().trim();
    }

    private static boolean hasAllowedExtension(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        return ALLOWED_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        int semicolonIdx = contentType.indexOf(';');
        String baseType = semicolonIdx >= 0 ? contentType.substring(0, semicolonIdx) : contentType;
        return baseType.trim().toLowerCase(Locale.ROOT);
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable", ex);
        }
    }
}
