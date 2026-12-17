package com.waregang.receivingservice.aichat.internal.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.IngestMarkdownResult;
import com.waregang.receivingservice.aichat.internal.application.MarkdownIngestionService;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.idempotency.internal.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.WebMvcConfig;
import com.waregang.receivingservice.security.Authority;
import com.waregang.receivingservice.security.UserPrincipal;
import com.waregang.receivingservice.security.configuration.SecurityConfiguration;
import com.waregang.receivingservice.security.configuration.SessionAuthenticationLoggingFilter;
import com.waregang.receivingservice.testutils.security.WithMockUserPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@Import(KnowledgeBaseControllerTest.MethodSecurityTestConfig.class)
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
@WebMvcTest(controllers = KnowledgeBaseController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        WebMvcConfig.class,
                        IdempotencyInterceptor.class,
                        SecurityConfiguration.class,
                        SessionAuthenticationLoggingFilter.class
                }
        ))
@WithMockUserPrincipal(authorities = {Authority.ADMIN})
class KnowledgeBaseControllerTest {

    private static final String DOCUMENTS_URL = "/api/receiving-service/ai-chat/v2/documents";

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }

    @Autowired
    private MockMvcTester mockMvcTester;

    @MockitoBean
    private MarkdownIngestionService markdownIngestionService;

    @Test
    void ingestMarkdown_adminWithValidFile_returns201() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                "# Rules\nAll pallets require an LPN.".getBytes(StandardCharsets.UTF_8)
        );
        when(markdownIngestionService.ingest(any(), any(UserPrincipal.class)))
                .thenReturn(new IngestMarkdownResult("rules.md", 2, "abc123"));

        mockMvcTester.post()
                .uri(DOCUMENTS_URL)
                .with(csrf())
                .multipart()
                .file(file)
                .assertThat()
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .extractingPath("$.filename").isEqualTo("rules.md");

        verify(markdownIngestionService).ingest(any(), any(UserPrincipal.class));
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.MANAGER})
    void ingestMarkdown_managerRole_returns403() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                "# Rules".getBytes(StandardCharsets.UTF_8)
        );

        mockMvcTester.post()
                .uri(DOCUMENTS_URL)
                .with(csrf())
                .multipart()
                .file(file)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        verifyNoInteractions(markdownIngestionService);
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.WORKER})
    void ingestMarkdown_workerRole_returns403() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rules.md",
                "text/markdown",
                "# Rules".getBytes(StandardCharsets.UTF_8)
        );

        mockMvcTester.post()
                .uri(DOCUMENTS_URL)
                .with(csrf())
                .multipart()
                .file(file)
                .assertThat()
                .hasStatus(HttpStatus.FORBIDDEN);

        verifyNoInteractions(markdownIngestionService);
    }

    @Test
    void ingestMarkdown_invalidFileError_returns400() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "rules.txt",
                "text/plain",
                "plain".getBytes(StandardCharsets.UTF_8)
        );
        when(markdownIngestionService.ingest(any(), any(UserPrincipal.class)))
                .thenThrow(AppException.of(AiChatErrorCode.UNSUPPORTED_FILE_TYPE));

        mockMvcTester.post()
                .uri(DOCUMENTS_URL)
                .with(csrf())
                .multipart()
                .file(file)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("ai-chat.unsupported-file-type");
    }
}
