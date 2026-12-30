package com.waregang.receivingservice.aichat.internal.seed;

import com.waregang.receivingservice.aichat.internal.application.MarkdownIngestionService;
import com.waregang.receivingservice.aichat.internal.config.KnowledgeBaseSeedProperties;
import com.waregang.receivingservice.common.fileutils.FileUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Ingests Markdown documents from a configurable directory into the pgvector
 * knowledge base in {@code dev} profile. Skips files whose filename and
 * SHA-256 content hash are already present in {@code vector_store} unless
 * {@code app.seed.docs.reset=true}.
 */
@Slf4j
@RequiredArgsConstructor
@Order(1)
@Profile("dev")
@EnableConfigurationProperties(KnowledgeBaseSeedProperties.class)
@Component
public class KnowledgeBaseSeeder implements CommandLineRunner {

    private static final String TRUNCATE_SQL = "TRUNCATE TABLE vector_store";
    private static final String EXISTS_BY_SOURCE_AND_HASH_SQL =
            "SELECT EXISTS (SELECT 1 FROM vector_store WHERE metadata->>'source' = ? AND metadata->>'documentHash' = ?)";

    private final MarkdownIngestionService ingestionService;
    private final JdbcTemplate jdbcTemplate;
    private final KnowledgeBaseSeedProperties properties;

    @Override
    public void run(String @NonNull ... args) {
        if (!properties.isEnabled()) {
            log.info("Dev knowledge base docs seed is disabled (app.seed.docs.enabled=false).");
            return;
        }

        Path docsDir = Path.of(properties.getDirectory());
        if (!Files.isDirectory(docsDir)) {
            log.warn("Dev knowledge base seed directory does not exist or is not a directory: '{}'; skipping.",
                    docsDir.toAbsolutePath());
            return;
        }

        List<Path> markdownFiles = listMarkdownFiles(docsDir);
        if (markdownFiles.isEmpty()) {
            log.info("No Markdown files found in '{}'; skipping knowledge base seed.", docsDir.toAbsolutePath());
            return;
        }

        if (properties.isReset()) {
            log.info("Resetting vector_store before dev docs seed (app.seed.docs.reset=true).");
            jdbcTemplate.execute(TRUNCATE_SQL);
        }

        long startNs = System.nanoTime();
        SeedStats stats = ingestFiles(markdownFiles);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        log.info(">>>> Knowledge base docs seed finished in {} ms (ingested={}, skipped={}, failed={}) <<<<",
                elapsedMs, stats.ingested, stats.skipped, stats.failed);
    }

    private List<Path> listMarkdownFiles(Path docsDir) {
        int maxDepth = properties.isRecursive() ? Integer.MAX_VALUE : 1;
        try (Stream<Path> stream = Files.walk(docsDir, maxDepth)) {
            return stream
                    .filter(Files::isRegularFile)
                    .filter(KnowledgeBaseSeeder::isMarkdownFile)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        } catch (IOException ex) {
            log.error("Failed to scan knowledge base seed directory '{}'.", docsDir.toAbsolutePath(), ex);
            return List.of();
        }
    }

    private SeedStats ingestFiles(List<Path> files) {
        int ingested = 0;
        int skipped = 0;
        int failed = 0;

        for (Path file : files) {
            String rawFilename = file.getFileName().toString();
            try {
                String filename = FileUtils.sanitizeFilename(rawFilename);
                byte[] bytes = Files.readAllBytes(file);
                String hash = FileUtils.sha256Hex(bytes);

                if (!properties.isReset() && isAlreadyIngested(filename, hash)) {
                    log.debug("Skipping unchanged knowledge base document '{}'.", filename);
                    skipped++;
                    continue;
                }

                ingestionService.ingestBytes(filename, bytes, null);
                ingested++;
            } catch (IOException | RuntimeException ex) {
                log.error("Failed to seed knowledge base document '{}': {}", rawFilename, ex.getMessage(), ex);
                failed++;
            }
        }

        return new SeedStats(ingested, skipped, failed);
    }

    private boolean isAlreadyIngested(String filename, String documentHash) {
        Boolean exists = jdbcTemplate.queryForObject(
                EXISTS_BY_SOURCE_AND_HASH_SQL,
                Boolean.class,
                filename,
                documentHash
        );
        return Boolean.TRUE.equals(exists);
    }

    private static boolean isMarkdownFile(Path path) {
        String lowerName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return lowerName.endsWith(".md") || lowerName.endsWith(".markdown");
    }

    private record SeedStats(int ingested, int skipped, int failed) {
    }
}
