package com.waregang.receivingservice.aichat.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.dto.IngestMarkdownResult;
import com.waregang.receivingservice.aichat.internal.config.AiChatProperties;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.common.IdGenerator;
import com.waregang.receivingservice.common.fileutils.FileErrorCode;
import com.waregang.receivingservice.common.fileutils.FileUtils;
import com.waregang.receivingservice.common.fileutils.MarkdownDocumentParser;
import com.waregang.receivingservice.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Validates uploaded Markdown files, parses sections, splits them into overlapping
 * token chunks, inserts the new version into {@link VectorStore} first, and deletes
 * prior chunks for the same {@code source} only after all new batches succeed.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarkdownIngestionService {

    private static final String FILENAME = "filename";
    private static final String SOURCE = "source";
    private static final String INGESTION_ID = "ingestionId";

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".md", ".markdown");
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "text/markdown",
            "text/x-markdown",
            "application/octet-stream"
    );

    private static final int SOURCE_LOCK_STRIPES = 64;
    private static final ReentrantLock[] SOURCE_LOCKS = createSourceLocks();

    private final MarkdownDocumentParser markdownParser;
    private final TokenTextSplitter tokenTextSplitter;
    private final VectorStore vectorStore;
    private final AiChatProperties ragProperties;

    private static ReentrantLock[] createSourceLocks() {
        ReentrantLock[] locks = new ReentrantLock[SOURCE_LOCK_STRIPES];
        for (int i = 0; i < SOURCE_LOCK_STRIPES; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

    public IngestMarkdownResult ingest(MultipartFile file, UserPrincipal admin) {
        String filename = FileUtils.validateAndNormalizeFilename(
                file,
                ragProperties.upload().maxFileSizeBytes(),
                ALLOWED_EXTENSIONS,
                ALLOWED_CONTENT_TYPES
        );

        byte[] bytes = FileUtils.readBytes(file);
        return ingestBytes(filename, bytes, admin);
    }

    public IngestMarkdownResult ingestBytes(String filename, byte[] bytes, UserPrincipal admin) {
        String normalizedFilename = FileUtils.sanitizeFilename(filename);
        if (normalizedFilename.isEmpty()) {
            throw AppException.of(FileErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with(FILENAME, filename);
        }
        if (bytes == null || bytes.length == 0) {
            throw AppException.of(FileErrorCode.EMPTY_FILE)
                    .with(FILENAME, normalizedFilename);
        }
        if (bytes.length > ragProperties.upload().maxFileSizeBytes()) {
            throw AppException.of(FileErrorCode.FILE_TOO_LARGE)
                    .with(FILENAME, normalizedFilename);
        }

        String rawMarkdown = FileUtils.decodeUtf8(bytes);
        if (FileUtils.containsNullByte(rawMarkdown)) {
            throw AppException.of(FileErrorCode.UNSUPPORTED_FILE_TYPE)
                    .with(FILENAME, normalizedFilename);
        }

        List<Document> sections = markdownParser.parse(rawMarkdown, normalizedFilename);
        if (sections.isEmpty()) {
            throw AppException.of(AiChatErrorCode.EMPTY_DOCUMENT_CONTENT)
                    .with(FILENAME, normalizedFilename);
        }

        List<Document> chunks = tokenTextSplitter.apply(sections).stream()
                .filter(chunk -> chunk.getText() != null && !chunk.getText().isBlank())
                .toList();
        if (chunks.isEmpty()) {
            throw AppException.of(AiChatErrorCode.EMPTY_DOCUMENT_CONTENT)
                    .with(FILENAME, normalizedFilename);
        }

        String documentHash = FileUtils.sha256Hex(bytes);
        String ingestionId = IdGenerator.generate().toString();
        Instant uploadedAt = Instant.now();
        enrichChunkMetadata(chunks, normalizedFilename, documentHash, ingestionId, admin, uploadedAt);

        ReentrantLock lock = SOURCE_LOCKS[Math.floorMod(normalizedFilename.hashCode(), SOURCE_LOCK_STRIPES)];
        lock.lock();
        try {
            addNewChunksOrRollback(chunks, ingestionId);
            deleteOldChunks(normalizedFilename, ingestionId);
        } finally {
            lock.unlock();
        }

        log.info("Ingested markdown document '{}' ({} chunks, ingestionId={}, hash={})",
                normalizedFilename, chunks.size(), ingestionId, documentHash);
        return new IngestMarkdownResult(normalizedFilename, chunks.size(), documentHash);
    }

    private void addNewChunksOrRollback(List<Document> chunks, String ingestionId) {
        try {
            addInBatches(chunks);
        } catch (RuntimeException ex) {
            cleanupPartialIngestion(ingestionId);
            throw ex;
        }
    }

    private void cleanupPartialIngestion(String ingestionId) {
        try {
            vectorStore.delete(new FilterExpressionBuilder().eq(INGESTION_ID, ingestionId).build());
        } catch (RuntimeException cleanupEx) {
            log.warn("Failed to clean up partial chunks for ingestionId={}", ingestionId, cleanupEx);
        }
    }

    private void deleteOldChunks(String filename, String ingestionId) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        var sameSourcePredicate = b.eq(SOURCE, filename);
        var currentIngestionIdPredicate = b.ne(INGESTION_ID, ingestionId);

        Filter.Expression filter = b
                .and(sameSourcePredicate, currentIngestionIdPredicate)
                .build();

        vectorStore.delete(filter);
    }

    private void enrichChunkMetadata(
            List<Document> chunks,
            String filename,
            String documentHash,
            String ingestionId,
            UserPrincipal admin,
            Instant uploadedAt
    ) {
        int totalChunks = chunks.size();
        String uploadedBy = admin != null ? admin.id().toString() : "system";
        String uploadedAtIso = uploadedAt.toString();

        for (int i = 0; i < totalChunks; i++) {
            Document chunk = chunks.get(i);
            chunk.getMetadata().put(SOURCE, filename);
            chunk.getMetadata().put(INGESTION_ID, ingestionId);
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
}
