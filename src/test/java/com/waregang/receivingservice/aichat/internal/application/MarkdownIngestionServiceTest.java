package com.waregang.receivingservice.aichat.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.dto.IngestMarkdownResult;
import com.waregang.receivingservice.aichat.internal.config.AiChatConfiguration;
import com.waregang.receivingservice.aichat.internal.config.AiChatProperties;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.common.fileutils.FileErrorCode;
import com.waregang.receivingservice.common.fileutils.MarkdownDocumentParser;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCallback;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.support.TransactionOperations;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class MarkdownIngestionServiceTest {

    @Mock
    private VectorStore vectorStore;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private TokenTextSplitter splitter;
    private MarkdownIngestionService service;
    private UserPrincipal admin;

    @BeforeEach
    void setUp() {
        AiChatProperties properties = new AiChatProperties(
                new AiChatProperties.Chunking(120, 0.15, 100, 10, 2),
                AiChatProperties.Upload.defaults(),
                AiChatProperties.Retrieval.defaults()
        );

        splitter = new AiChatConfiguration().markdownTokenTextSplitter(properties);
        service = new MarkdownIngestionService(
                new MarkdownDocumentParser(),
                splitter,
                vectorStore,
                properties,
                jdbcTemplate,
                TransactionOperations.withoutTransaction()
        );
        admin = new UserPrincipal(
                UUID.randomUUID(),
                "admin@warehouse.com",
                "WH-001",
                Set.of(new SimpleGrantedAuthority(Authority.ADMIN.name()))
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void ingest_validMarkdown_replacesPreviousChunksAndBatchesInserts() {
        String content = """
                # Rules

                ## Section A
                Rule A explains pallet inspection procedures in clear operational detail for all operators.

                ## Section B
                Rule B explains cold chain verification steps and temperature limits for inbound freight.

                ## Section C
                Rule C explains hazardous material isolation and secondary containment rules on the dock.
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "reglament.md",
                "text/markdown",
                content.getBytes(StandardCharsets.UTF_8)
        );

        IngestMarkdownResult result = service.ingest(file, admin);

        assertThat(result.filename()).isEqualTo("reglament.md");
        assertThat(result.chunksStored()).isEqualTo(3);
        assertThat(result.documentHash()).hasSize(64);

        ArgumentCaptor<List<Document>> batchCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Filter.Expression> filterCaptor = ArgumentCaptor.forClass(Filter.Expression.class);
        InOrder order = inOrder(vectorStore);
        order.verify(vectorStore, times(2)).add(batchCaptor.capture());
        order.verify(vectorStore).delete(filterCaptor.capture());

        assertThat(filterCaptor.getValue().type()).isEqualTo(Filter.ExpressionType.AND);

        List<Document> allStored = batchCaptor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(allStored).hasSize(3);
        assertThat(allStored.getFirst().getMetadata())
                .containsEntry("source", "reglament.md")
                .containsKey("ingestionId")
                .containsEntry("chunkIndex", 0)
                .containsEntry("totalChunks", 3)
                .containsEntry("documentHash", result.documentHash())
                .containsEntry("uploadedBy", admin.id().toString());
    }

    @Test
    void ingest_emptyFile_throwsAppException() {
        MockMultipartFile empty = new MockMultipartFile("file", "rules.md", "text/markdown", new byte[0]);

        assertThatThrownBy(() -> service.ingest(empty, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.EMPTY_FILE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingest_unsupportedExtension_throwsAppException() {
        MockMultipartFile pdf = new MockMultipartFile(
                "file",
                "rules.pdf",
                "application/pdf",
                "dummy".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> service.ingest(pdf, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.UNSUPPORTED_FILE_TYPE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingest_oversizedFile_throwsAppException() {
        AiChatProperties strictProperties = new AiChatProperties(
                AiChatProperties.Chunking.defaults(),
                new AiChatProperties.Upload(10),
                AiChatProperties.Retrieval.defaults()
        );
        MarkdownIngestionService strictService = new MarkdownIngestionService(
                new MarkdownDocumentParser(),
                splitter,
                vectorStore,
                strictProperties,
                jdbcTemplate,
                TransactionOperations.withoutTransaction()
        );
        MockMultipartFile large = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                "# Heading\nThis content exceeds ten bytes.".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> strictService.ingest(large, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.FILE_TOO_LARGE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingest_whitespaceOnlyMarkdown_throwsAppExceptionWithoutDeletingExisting() {
        MockMultipartFile blank = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                "   \n\n  ".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> service.ingest(blank, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(AiChatErrorCode.EMPTY_DOCUMENT_CONTENT);

        verify(vectorStore, times(0)).delete(any(Filter.Expression.class));
        verifyNoInteractions(vectorStore);
    }

    @Test
    @SuppressWarnings("unchecked")
    void ingest_windowsPathAndMixedCase_normalizesToLowercaseBasename() {
        String content = "# Rules\n\nAll pallets require a verified LPN label before put-away.";
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "C:\\Users\\admin\\docs\\Receiving_Rules.MD",
                "text/markdown",
                content.getBytes(StandardCharsets.UTF_8)
        );

        IngestMarkdownResult result = service.ingest(file, admin);

        assertThat(result.filename()).isEqualTo("receiving_rules.md");
        ArgumentCaptor<List<Document>> batchCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Filter.Expression> filterCaptor = ArgumentCaptor.forClass(Filter.Expression.class);
        InOrder order = inOrder(vectorStore);
        order.verify(vectorStore).add(batchCaptor.capture());
        order.verify(vectorStore).delete(filterCaptor.capture());

        assertThat(batchCaptor.getValue().getFirst().getMetadata())
                .containsEntry("source", "receiving_rules.md")
                .containsKey("ingestionId");
        assertThat(filterCaptor.getValue().type()).isEqualTo(Filter.ExpressionType.AND);
        assertThat(filterCaptor.getValue().left()).isEqualTo(
                new Filter.Expression(Filter.ExpressionType.EQ, new Filter.Key("source"), new Filter.Value("receiving_rules.md"))
        );
    }

    @Test
    void ingest_vectorStoreAddFails_propagatesExceptionWithoutDeletingOldChunks() {
        String content = "# Rules\n\nAll pallets require a verified LPN label before put-away.";
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                content.getBytes(StandardCharsets.UTF_8)
        );
        doThrow(new IllegalStateException("embedding timeout")).when(vectorStore).add(any());

        assertThatThrownBy(() -> service.ingest(file, admin))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("embedding timeout");

        verify(jdbcTemplate).execute(
                org.mockito.ArgumentMatchers.eq("SELECT pg_advisory_xact_lock(hashtext(?))"),
                any(PreparedStatementCallback.class)
        );
        verify(vectorStore, times(0)).delete(any(Filter.Expression.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            ".md",
            ".markdown",
            "..md",
            "dir/.md",
            "/",
            "C:\\",
            "rules\0.md",
            "rules*.md",
            "rules:alt.md"
    })
    void ingest_invalidOrDangerousFilename_throwsUnsupportedFileType(String originalFilename) {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                originalFilename,
                "text/markdown",
                "# Valid\nContent".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> service.ingest(file, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.UNSUPPORTED_FILE_TYPE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingest_textPlainContentTypeDisguisedAsMd_throwsUnsupportedFileType() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "notes.md",
                "text/plain",
                "# Heading\nPlain text disguised as markdown.".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> service.ingest(file, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.UNSUPPORTED_FILE_TYPE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingest_nullByteInsideContent_throwsUnsupportedFileType() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                "# Heading\nBad\0content.".getBytes(StandardCharsets.UTF_8)
        );

        assertThatThrownBy(() -> service.ingest(file, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.UNSUPPORTED_FILE_TYPE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingestBytes_blankFilename_throwsUnsupportedFileType() {
        byte[] content = "# Heading\nContent".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> service.ingestBytes("   ", content, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.UNSUPPORTED_FILE_TYPE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingestBytes_nullOrEmptyBytes_throwsEmptyFile() {
        byte[] empty = new byte[0];

        assertThatThrownBy(() -> service.ingestBytes("rules.md", null, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.EMPTY_FILE);
        assertThatThrownBy(() -> service.ingestBytes("rules.md", empty, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.EMPTY_FILE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingestBytes_oversizedBytes_throwsFileTooLarge() {
        AiChatProperties strictProperties = new AiChatProperties(
                AiChatProperties.Chunking.defaults(),
                new AiChatProperties.Upload(5),
                AiChatProperties.Retrieval.defaults()
        );
        MarkdownIngestionService strictService = new MarkdownIngestionService(
                new MarkdownDocumentParser(),
                splitter,
                vectorStore,
                strictProperties,
                jdbcTemplate,
                TransactionOperations.withoutTransaction()
        );
        byte[] large = "# Heading\nMore than five bytes".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> strictService.ingestBytes("rules.md", large, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(FileErrorCode.FILE_TOO_LARGE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingestBytes_splitterProducesNoNonBlankChunks_throwsEmptyDocumentContent() {
        TokenTextSplitter emptySplitter = org.mockito.Mockito.mock(TokenTextSplitter.class);
        org.mockito.Mockito.when(emptySplitter.apply(any())).thenReturn(List.of(new Document("   ")));
        MarkdownIngestionService customService = new MarkdownIngestionService(
                new MarkdownDocumentParser(),
                emptySplitter,
                vectorStore,
                AiChatProperties.defaults(),
                jdbcTemplate,
                TransactionOperations.withoutTransaction()
        );
        byte[] content = "# Heading\nSome valid markdown content.".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> customService.ingestBytes("rules.md", content, admin))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getErrorCode())
                .isEqualTo(AiChatErrorCode.EMPTY_DOCUMENT_CONTENT);

        verifyNoInteractions(vectorStore);
    }
}
