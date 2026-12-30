package com.waregang.receivingservice.aichat;

import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.testutils.BaseIT;
import com.waregang.receivingservice.testutils.security.HttpTestUtils;
import com.waregang.receivingservice.testutils.security.WithMockUserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@AutoConfigureMockMvc
class MarkdownIngestionIT extends BaseIT {

    private static final String DOCUMENTS_URL = "/api/receiving-service/ai-chat/v2/documents";
    private static final int EMBEDDING_DIMENSIONS = 768;

    @Autowired
    private MockMvcTester mockMvcTester;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private com.waregang.receivingservice.aichat.internal.application.MarkdownIngestionService ingestionService;

    @MockitoBean
    private EmbeddingModel embeddingModel;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("TRUNCATE TABLE vector_store");

        when(embeddingModel.dimensions()).thenReturn(EMBEDDING_DIMENSIONS);
        when(embeddingModel.embed(any(List.class), any(EmbeddingOptions.class), any(BatchingStrategy.class)))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    List<Document> docs = invocation.getArgument(0);
                    return docs.stream()
                            .map(ignored -> unitVector())
                            .toList();
                });
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.ADMIN})
    void ingestMarkdown_validFileAndReupload_persistsAndReplacesChunksInPgVector() throws IOException {
        byte[] sampleBytes = new ClassPathResource("aichat/sample-receiving-reglament.md")
                .getContentAsByteArray();
        MockMultipartFile initialFile = new MockMultipartFile(
                "file",
                "sample-receiving-reglament.md",
                "text/markdown",
                sampleBytes
        );

        var initialResponse = mockMvcTester.post()
                .uri(DOCUMENTS_URL)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .multipart()
                .file(initialFile)
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson();

        initialResponse.extractingPath("$.filename").isEqualTo("sample-receiving-reglament.md");

        List<Map<String, Object>> storedRows = jdbcTemplate.queryForList(
                """
                SELECT content,
                       metadata->>'source' AS source,
                       metadata->>'section' AS section,
                       metadata->>'title' AS title,
                       metadata->>'chunkIndex' AS chunk_index,
                       metadata->>'totalChunks' AS total_chunks,
                       metadata->>'documentHash' AS document_hash
                FROM vector_store
                ORDER BY (metadata->>'chunkIndex')::int
                """
        );

        assertThat(storedRows)
                .hasSizeGreaterThanOrEqualTo(4)
                .allSatisfy(row -> {
                    assertThat(row)
                            .containsEntry("source", "sample-receiving-reglament.md")
                            .containsEntry("title", "Warehouse Receiving Regulations");
                    assertThat((String) row.get("content")).doesNotContain("\r").isNotBlank();
                    assertThat((String) row.get("document_hash")).hasSize(64);
                });
        assertThat(storedRows.getFirst())
                .containsEntry("section", "Warehouse Receiving Regulations > 1. General Rules");
        assertThat(storedRows.getFirst().get("content"))
                .asString()
                .startsWith("## 1. General Rules");

        // Re-upload updated markdown with the same filename -> old chunks must be replaced
        String updatedMarkdown = """
                # Updated Rules

                ## 1. Single Replacement Rule
                Updated rule text replaces all previous chunks for this filename.
                """;
        MockMultipartFile updatedFile = new MockMultipartFile(
                "file",
                "sample-receiving-reglament.md",
                "text/markdown",
                updatedMarkdown.getBytes(StandardCharsets.UTF_8)
        );

        mockMvcTester.post()
                .uri(DOCUMENTS_URL)
                .with(csrf())
                .header(HttpTestUtils.IDEMPOTENCY_HEADER, HttpTestUtils.newIdempotencyKey())
                .multipart()
                .file(updatedFile)
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.chunksStored").isEqualTo(1);

        List<Map<String, Object>> replacedRows = jdbcTemplate.queryForList(
                "SELECT content, metadata->>'section' AS section FROM vector_store"
        );
        assertThat(replacedRows).hasSize(1);
        assertThat(replacedRows.getFirst())
                .containsEntry("section", "Updated Rules > 1. Single Replacement Rule");
        assertThat(replacedRows.getFirst().get("content"))
                .asString()
                .contains("Updated rule text replaces all previous chunks for this filename.");
    }

    @Test
    void ingestBytes_concurrentSameSource_serializesWithAdvisoryLockAndRetainsDocument() throws Exception {
        byte[] v1 = "# Rules\n\nVersion one warehouse receiving rules for dock workers.".getBytes(StandardCharsets.UTF_8);
        byte[] v2 = "# Rules\n\nVersion two warehouse receiving rules for dock workers.".getBytes(StandardCharsets.UTF_8);

        try (var pool = Executors.newFixedThreadPool(2)) {
            Future<?> f1 = pool.submit(() -> ingestionService.ingestBytes("rules.md", v1, null));
            Future<?> f2 = pool.submit(() -> ingestionService.ingestBytes("rules.md", v2, null));
            f1.get(10, TimeUnit.SECONDS);
            f2.get(10, TimeUnit.SECONDS);
        }

        List<String> ingestionIds = jdbcTemplate.queryForList(
                "SELECT DISTINCT metadata->>'ingestionId' FROM vector_store WHERE metadata->>'source' = 'rules.md'",
                String.class
        );
        assertThat(ingestionIds).hasSize(1);
    }

    private static float[] unitVector() {
        float[] vector = new float[EMBEDDING_DIMENSIONS];
        vector[0] = 1.0f;
        return vector;
    }
}
