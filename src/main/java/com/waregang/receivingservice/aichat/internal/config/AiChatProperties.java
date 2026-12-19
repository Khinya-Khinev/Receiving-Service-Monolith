package com.waregang.receivingservice.aichat.internal.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for {@code aichat} document chunking and upload limits.
 */
@Validated
@ConfigurationProperties(prefix = "app.ai-chat")
public record AiChatProperties(
        @Valid @DefaultValue Chunking chunking,
        @Valid @DefaultValue Upload upload,
        @Valid @DefaultValue Retrieval retrieval
) {

    public record Chunking(
            @Min(64) @Max(510)
            @DefaultValue("450")
            int chunkSize,

            @DecimalMin("0.0") @DecimalMax(value = "0.5", inclusive = false)
            @DefaultValue("0.15")
            double overlapRatio,

            @Min(1)
            @DefaultValue("100")
            int minChunkSizeChars,

            @Min(1)
            @DefaultValue("10")
            int minChunkLengthToEmbed,

            @Positive
            @DefaultValue("25")
            int batchSize
    ) {
        public static Chunking defaults() {
            return new Chunking(
                    450,
                    0.15,
                    100,
                    10,
                    25);
        }
    }

    public record Upload(
            @Positive
            @DefaultValue("8388608")
            long maxFileSizeBytes
    ) {
        public static Upload defaults() {
            return new Upload(8L * 1024 * 1024);
        }
    }

    public record Retrieval(
            @Min(1) @Max(20)
            @DefaultValue("5")
            int topK,

            @DecimalMin("0.0") @DecimalMax("1.0")
            @DefaultValue("0.5")
            double similarityThreshold
    ) {
        public static Retrieval defaults() {
            return new Retrieval(5, 0.5);
        }
    }

    public static AiChatProperties defaults() {
        return new AiChatProperties(Chunking.defaults(), Upload.defaults(), Retrieval.defaults());
    }
}
