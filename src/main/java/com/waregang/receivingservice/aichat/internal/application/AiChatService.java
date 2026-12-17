package com.waregang.receivingservice.aichat.internal.application;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.aichat.internal.application.dto.AskQuestionResult;
import com.waregang.receivingservice.aichat.internal.application.dto.SourceCitation;
import com.waregang.receivingservice.aichat.internal.domain.AiChatErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Answers user questions against ingested warehouse regulations using the
 * configured RAG {@link ChatClient}.
 */
@RequiredArgsConstructor
@Service
public class AiChatService {

    private static final String SOURCE_KEY = "source";
    private static final String SECTION_KEY = "section";

    private final ChatClient chatClient;

    public AskQuestionResult ask(String question) {
        ChatClientResponse clientResponse = chatClient.prompt()
                .user(question)
                .call()
                .chatClientResponse();

        String answer = extractAnswer(clientResponse);
        List<SourceCitation> sources = extractSources(clientResponse);
        return new AskQuestionResult(answer, sources);
    }

    private String extractAnswer(ChatClientResponse clientResponse) {
        ChatResponse chatResponse = clientResponse != null ? clientResponse.chatResponse() : null;
        Generation result = chatResponse != null ? chatResponse.getResult() : null;
        AssistantMessage output = result != null ? result.getOutput() : null;
        String text = output != null ? output.getText() : null;

        if (text == null || text.isBlank())
            throw AppException.of(AiChatErrorCode.EMPTY_MODEL_RESPONSE);

        return text.trim();
    }

    private List<SourceCitation> extractSources(ChatClientResponse clientResponse) {
        if (clientResponse == null || clientResponse.context() == null) {
            return List.of();
        }

        Object rawDocuments = clientResponse.context().get(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT);
        if (!(rawDocuments instanceof List<?> documents)) {
            return List.of();
        }

        Set<SourceCitation> citations = new LinkedHashSet<>();
        for (Object item : documents) {
            if (item instanceof Document document) {
                Map<String, Object> metadata = document.getMetadata();

                String source = asNonBlankString(metadata.get(SOURCE_KEY));
                String section = asNonBlankString(metadata.get(SECTION_KEY));

                if (source != null || section != null) {
                    citations.add(new SourceCitation(source, section));
                }
            }
        }
        return List.copyOf(citations);
    }

    private String asNonBlankString(Object value) {
        if (value == null) return null;

        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }
}
