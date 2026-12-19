package com.waregang.receivingservice.aichat.internal.application;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.waregang.receivingservice.aichat.internal.config.AiChatConfiguration;
import com.waregang.receivingservice.aichat.internal.config.AiChatProperties;
import com.waregang.receivingservice.common.fileutils.MarkdownDocumentParser;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownChunkFormattingTest {

    private final MarkdownDocumentParser parser = new MarkdownDocumentParser();
    private final Encoding encoding = Encodings.newDefaultEncodingRegistry()
            .getEncoding(EncodingType.CL100K_BASE);

    @Test
    void split_sampleReglamentFixture_formatsCleanOverlappingChunksWithinTokenLimit() throws IOException {
        AiChatProperties properties = new AiChatProperties(
                new AiChatProperties.Chunking(180, 0.15, 50, 10, 25),
                AiChatProperties.Upload.defaults(),
                AiChatProperties.Retrieval.defaults()
        );

        TokenTextSplitter splitter = new AiChatConfiguration().markdownTokenTextSplitter(properties);

        String markdown = new ClassPathResource("aichat/sample-receiving-reglament.md")
                .getContentAsString(StandardCharsets.UTF_8);

        List<Document> sections = parser.parse(markdown, "sample-receiving-reglament.md");
        List<Document> chunks = splitter.apply(sections);

        assertThat(chunks).hasSizeGreaterThan(sections.size());

        for (Document chunk : chunks) {
            String text = chunk.getText();
            assertThat(text).isNotBlank();
            assertThat(text).doesNotContain("\r");
            assertThat(text).doesNotContain("---\ntitle:");
            assertThat(encoding.countTokens(text)).isLessThanOrEqualTo(180);
            assertThat(chunk.getMetadata())
                    .containsEntry("source", "sample-receiving-reglament.md")
                    .containsEntry("title", "Warehouse Receiving Regulations")
                    .containsKey("section");
        }

        List<Document> procedureChunks = chunks.stream()
                .filter(c -> "Warehouse Receiving Regulations > 4. Detailed Receiving Procedure"
                        .equals(c.getMetadata().get("section")))
                .toList();

        assertThat(procedureChunks).hasSizeGreaterThanOrEqualTo(2);
        assertThat(procedureChunks.getFirst().getText())
                .startsWith("## 4. Detailed Receiving Procedure");

        // Verify consecutive chunks share overlapping trailing/leading words (~15% overlap)
        String firstText = procedureChunks.get(0).getText();
        String secondText = procedureChunks.get(1).getText();
        String trailingSnippet = lastWords(firstText, 8);
        assertThat(secondText).contains(trailingSnippet);
    }

    private static String lastWords(String text, int count) {
        String[] words = text.trim().split("\\s+");
        int start = Math.max(0, words.length - count);
        return String.join(" ", List.of(words).subList(start, words.length));
    }
}
