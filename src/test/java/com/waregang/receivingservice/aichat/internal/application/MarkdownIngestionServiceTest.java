package com.waregang.receivingservice.aichat.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.utils.MarkdownDocumentParser;
import com.waregang.receivingservice.aichat.internal.config.AiChatConfiguration;
import com.waregang.receivingservice.aichat.internal.config.AiChatProperties;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class MarkdownIngestionServiceTest {

    @Mock
    private VectorStore vectorStore;

    private TokenTextSplitter splitter;
    private MarkdownIngestionService service;
    private UserPrincipal admin;

    @BeforeEach
    void setUp() {
        AiChatProperties properties = new AiChatProperties(
                new AiChatProperties.Chunking(120, 0.15, 100, 10, 2),
                AiChatProperties.Upload.defaults()
        );

        splitter = new AiChatConfiguration().markdownTokenTextSplitter(properties);
        service = new MarkdownIngestionService(new MarkdownDocumentParser(), splitter, vectorStore, properties);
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

        ArgumentCaptor<Filter.Expression> filterCaptor = ArgumentCaptor.forClass(Filter.Expression.class);
        verify(vectorStore).delete(filterCaptor.capture());
        assertThat(filterCaptor.getValue().type()).isEqualTo(Filter.ExpressionType.EQ);

        ArgumentCaptor<List<Document>> batchCaptor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore, times(2)).add(batchCaptor.capture());
        List<Document> allStored = batchCaptor.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(allStored).hasSize(3);
        assertThat(allStored.getFirst().getMetadata())
                .containsEntry("source", "reglament.md")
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
                .isEqualTo(AiChatErrorCode.EMPTY_FILE);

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
                .isEqualTo(AiChatErrorCode.UNSUPPORTED_FILE_TYPE);

        verifyNoInteractions(vectorStore);
    }

    @Test
    void ingest_oversizedFile_throwsAppException() {
        AiChatProperties strictProperties = new AiChatProperties(
                AiChatProperties.Chunking.defaults(),
                new AiChatProperties.Upload(10)
        );
        MarkdownIngestionService strictService = new MarkdownIngestionService(
                new MarkdownDocumentParser(),
                splitter,
                vectorStore,
                strictProperties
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
                .isEqualTo(AiChatErrorCode.FILE_TOO_LARGE);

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
}
