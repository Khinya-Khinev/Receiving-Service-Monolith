package com.waregang.receivingservice.aichat.internal.config;

import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring AI component configuration for {@code aichat}.
 */
@Configuration
@EnableConfigurationProperties(AiChatProperties.class)
public class AiChatConfiguration {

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
}
