package com.waregang.receivingservice.aichat.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.dto.AskQuestionResult;
import com.waregang.receivingservice.aichat.internal.application.dto.SourceCitation;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiChatServiceTest {

    @Mock
    private ChatClient chatClient;
    @Mock
    private ChatClient.ChatClientRequestSpec requestSpec;
    @Mock
    private ChatClient.CallResponseSpec callResponseSpec;

    private AiChatService aiChatService;

    @BeforeEach
    void setUp() {
        aiChatService = new AiChatService(chatClient);
    }

    @Test
    void ask_validQuestionWithDocuments_returnsAnswerAndDeduplicatedSources() {
        String question = "Can a manager close a receipt while a worker is still scanning?";
        Document first = Document.builder()
                .text("A receipt cannot be closed while a worker session is active.")
                .metadata(Map.of("source", "03-manager-guide.md", "section", "Closing a Goods Receipt"))
                .build();
        Document duplicate = Document.builder()
                .text("Zero active worker sessions are required.")
                .metadata(Map.of("source", "03-manager-guide.md", "section", "Closing a Goods Receipt"))
                .build();
        Document second = Document.builder()
                .text("Goods Receipt lifecycle rules.")
                .metadata(Map.of("source", "02-state-machines-and-lifecycles.md", "section", "Goods Receipt Lifecycle"))
                .build();
        ChatResponse chatResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("  No, all workers must finish first.  "))));
        ChatClientResponse clientResponse = ChatClientResponse.builder()
                .chatResponse(chatResponse)
                .context(Map.of(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of(first, duplicate, second)))
                .build();
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(question)).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatClientResponse()).thenReturn(clientResponse);

        AskQuestionResult result = aiChatService.ask(question);

        assertThat(result.answer()).isEqualTo("No, all workers must finish first.");
        assertThat(result.sources()).containsExactly(
                new SourceCitation("03-manager-guide.md", "Closing a Goods Receipt"),
                new SourceCitation("02-state-machines-and-lifecycles.md", "Goods Receipt Lifecycle")
        );
        verify(requestSpec).user(question);
    }

    @Test
    void ask_noRetrievedDocuments_returnsAnswerWithEmptySources() {
        String question = "What is the weather outside?";
        ChatResponse chatResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("Not covered in regulations."))));
        ChatClientResponse clientResponse = ChatClientResponse.builder()
                .chatResponse(chatResponse)
                .context(Map.of())
                .build();
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(question)).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatClientResponse()).thenReturn(clientResponse);

        AskQuestionResult result = aiChatService.ask(question);

        assertThat(result.answer()).isEqualTo("Not covered in regulations.");
        assertThat(result.sources()).isEmpty();
    }

    @Test
    void ask_blankModelResponse_throwsEmptyModelResponse() {
        String question = "How does put-away work?";
        ChatResponse chatResponse = new ChatResponse(List.of(new Generation(new AssistantMessage("   "))));
        ChatClientResponse clientResponse = ChatClientResponse.builder()
                .chatResponse(chatResponse)
                .context(Map.of())
                .build();
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(question)).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callResponseSpec);
        when(callResponseSpec.chatClientResponse()).thenReturn(clientResponse);

        assertThatThrownBy(() -> aiChatService.ask(question))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == AiChatErrorCode.EMPTY_MODEL_RESPONSE);
    }
}
