package com.waregang.receivingservice.aichat.internal.api;

import com.waregang.receivingservice.aichat.internal.api.dto.AskQuestionRequest;
import com.waregang.receivingservice.aichat.internal.api.dto.AskQuestionResponse;
import com.waregang.receivingservice.aichat.internal.application.AiChatService;
import com.waregang.receivingservice.aichat.internal.application.dto.AskQuestionResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/receiving-service/ai-chat/{version}")
public class AiChatController {

    private final AiChatService aiChatService;

    @PostMapping(path = "/questions", version = "2")
    public ResponseEntity<AskQuestionResponse> askQuestion(
            @Valid @RequestBody AskQuestionRequest request
    ) {
        AskQuestionResult result = aiChatService.ask(request.question());
        return ResponseEntity.ok(AskQuestionResponse.from(result));
    }
}
