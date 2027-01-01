package com.waregang.receivingservice.aichat.internal.api;

import com.khinya.exceptionhandling.ExceptionHandlingAutoConfiguration;
import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.AiChatService;
import com.waregang.receivingservice.aichat.internal.application.dto.AskQuestionResult;
import com.waregang.receivingservice.aichat.internal.application.dto.SourceCitation;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import com.waregang.receivingservice.idempotency.internal.web.IdempotencyInterceptor;
import com.waregang.receivingservice.idempotency.internal.config.WebMvcConfig;
import com.waregang.receivingservice.security.Authority;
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
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@ActiveProfiles("test")
@Import(AiChatControllerTest.MethodSecurityTestConfig.class)
@ImportAutoConfiguration(ExceptionHandlingAutoConfiguration.class)
@WebMvcTest(controllers = AiChatController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        WebMvcConfig.class,
                        IdempotencyInterceptor.class,
                        SecurityConfiguration.class,
                        SessionAuthenticationLoggingFilter.class
                }
        ))
@WithMockUserPrincipal(authorities = {Authority.WORKER})
class AiChatControllerTest {

    private static final String QUESTIONS_URL = "/api/receiving-service/ai-chat/2/questions";

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }

    @Autowired
    private MockMvcTester mockMvcTester;

    @MockitoBean
    private AiChatService aiChatService;

    @Test
    void askQuestion_workerWithValidQuestion_returns200WithAnswerAndSources() {
        String question = "When does put-away start?";
        AskQuestionResult result = new AskQuestionResult(
                "Put-away starts when a worker completes their session.",
                List.of(new SourceCitation("06-putaway-and-discrepancies.md", "Put-Away Handoff > When Put-Away Starts"))
        );
        when(aiChatService.ask(question)).thenReturn(result);

        mockMvcTester.post()
                .uri(QUESTIONS_URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question": "When does put-away start?"}
                        """)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .satisfies(json -> {
                    json.assertThat().extractingPath("$.answer")
                            .isEqualTo("Put-away starts when a worker completes their session.");
                    json.assertThat().extractingPath("$.sources[0].source")
                            .isEqualTo("06-putaway-and-discrepancies.md");
                    json.assertThat().extractingPath("$.sources[0].section")
                            .isEqualTo("Put-Away Handoff > When Put-Away Starts");
                });

        verify(aiChatService).ask(question);
    }

    @Test
    void askQuestion_blankQuestion_returns400() {
        mockMvcTester.post()
                .uri(QUESTIONS_URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question": "   "}
                        """)
                .assertThat()
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(aiChatService);
    }

    @Test
    void askQuestion_emptyModelResponse_returns502() {
        String question = "When does put-away start?";
        when(aiChatService.ask(question))
                .thenThrow(AppException.of(AiChatErrorCode.EMPTY_MODEL_RESPONSE));

        mockMvcTester.post()
                .uri(QUESTIONS_URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question": "When does put-away start?"}
                        """)
                .assertThat()
                .hasStatus(HttpStatus.BAD_GATEWAY)
                .bodyJson()
                .extractingPath("$.error_code").isEqualTo("ai-chat.empty-model-response");
    }

    @Test
    @WithMockUserPrincipal(authorities = {Authority.MANAGER})
    void askQuestion_managerWithValidQuestion_returns200() {
        String question = "When does put-away start?";
        AskQuestionResult result = new AskQuestionResult(
                "Put-away starts when a worker completes their session.",
                List.of(new SourceCitation("06-putaway-and-discrepancies.md", "Put-Away Handoff > When Put-Away Starts"))
        );
        when(aiChatService.ask(question)).thenReturn(result);

        mockMvcTester.post()
                .uri(QUESTIONS_URL)
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question": "When does put-away start?"}
                        """)
                .assertThat()
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .extractingPath("$.answer")
                .isEqualTo("Put-away starts when a worker completes their session.");

        verify(aiChatService).ask(question);
    }
}
