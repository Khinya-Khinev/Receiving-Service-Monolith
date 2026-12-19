package com.waregang.receivingservice.aichat.internal.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring AI component configuration for {@code aichat}.
 */
@Configuration
@EnableConfigurationProperties(AiChatProperties.class)
public class AiChatConfiguration {

    private static final String DEFAULT_SYSTEM_PROMPT = """
            You are a helpful warehouse receiving assistant for managers and workers.
            Answer questions strictly based on the provided warehouse regulation context.
            Keep answers clear, concise, and practical for dock operations.
            If the provided context does not contain the answer, clearly say that it is not covered in the warehouse regulations in your database.
            """;

    @Bean
    public TokenTextSplitter markdownTokenTextSplitter(AiChatProperties properties) {
        AiChatProperties.Chunking chunking = properties.chunking();
        int overlapTokens = (int) Math.round(chunking.chunkSize() * chunking.overlapRatio());

        return TokenTextSplitter.builder()
                .withChunkSize(chunking.chunkSize())
                .withChunkOverlap(overlapTokens)
                .withMinChunkSizeChars(chunking.minChunkSizeChars())
                .withMinChunkLengthToEmbed(chunking.minChunkLengthToEmbed())
                .withKeepSeparator(true)
                .build();
    }

    @Bean
    public RetrievalAugmentationAdvisor retrievalAugmentationAdvisor(
            VectorStore vectorStore,
            AiChatProperties properties
    ) {
        AiChatProperties.Retrieval retrieval = properties.retrieval();

        VectorStoreDocumentRetriever retriever = VectorStoreDocumentRetriever.builder()
                .vectorStore(vectorStore)
                .topK(retrieval.topK())
                .similarityThreshold(retrieval.similarityThreshold())
                .build();

        ContextualQueryAugmenter queryAugmenter = ContextualQueryAugmenter.builder()
                .allowEmptyContext(false)
                .build();

        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retriever)
                .queryAugmenter(queryAugmenter)
                .build();
    }

    @Bean
    public ChatClient aiChatClient(
            ChatClient.Builder chatClientBuilder,
            RetrievalAugmentationAdvisor retrievalAugmentationAdvisor
    ) {
        return chatClientBuilder
                .defaultSystem(DEFAULT_SYSTEM_PROMPT)
                .defaultAdvisors(retrievalAugmentationAdvisor)
                .build();
    }
}
