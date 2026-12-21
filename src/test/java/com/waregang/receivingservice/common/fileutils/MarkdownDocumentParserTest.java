package com.waregang.receivingservice.common.fileutils;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownDocumentParserTest {

    private final MarkdownDocumentParser parser = new MarkdownDocumentParser();

    @Test
    void parse_sampleReglamentFixture_extractsCleanFormattedSectionsAndMetadata() throws IOException {
        String markdown = new ClassPathResource("aichat/sample-receiving-reglament.md")
                .getContentAsString(StandardCharsets.UTF_8);

        List<Document> sections = parser.parse(markdown, "sample-receiving-reglament.md");

        assertThat(sections).hasSize(4);

        Document generalRules = sections.get(0);
        assertThat(generalRules.getText()).isEqualTo("""
                ## 1. General Rules

                All inbound deliveries must arrive with an approved Advanced Shipping Notice (ASN).
                Dock supervisors verify seal numbers before opening trailer doors.""");
        assertThat(generalRules.getMetadata())
                .containsEntry("source", "sample-receiving-reglament.md")
                .containsEntry("title", "Warehouse Receiving Regulations")
                .containsEntry("department", "Inbound Logistics")
                .containsEntry("section", "Warehouse Receiving Regulations > 1. General Rules");

        Document damagedGoods = sections.get(1);
        assertThat(damagedGoods.getText()).isEqualTo("""
                ### 2.1 Damaged Goods

                Quarantine any pallet showing crushed corners, torn shrink-wrap, or moisture staining.
                Attach a red hold tag with the ASN reference and notify the shift manager immediately.""");
        assertThat(damagedGoods.getMetadata())
                .containsEntry("section", "Warehouse Receiving Regulations > 2. Pallet Inspection > 2.1 Damaged Goods");

        Document scannerConfig = sections.get(2);
        assertThat(scannerConfig.getText()).isEqualTo("""
                ## 3. Scanner Configuration

                ```yaml
                # Default handheld scanner profile (do not treat as a Markdown heading)
                scanner:
                  mode: barcode-1d-2d
                  timeoutSeconds: 30
                ```""");
        assertThat(scannerConfig.getMetadata())
                .containsEntry("section", "Warehouse Receiving Regulations > 3. Scanner Configuration");

        Document procedure = sections.get(3);
        assertThat(procedure.getMetadata())
                .containsEntry("section", "Warehouse Receiving Regulations > 4. Detailed Receiving Procedure");
        assertThat(procedure.getText()).startsWith("## 4. Detailed Receiving Procedure\n\nStep one requires");
    }

    @Test
    void parse_crlfAndBomAndExtraBlankLines_normalizesCleanly() {
        String raw = "\uFEFF# Policy\r\n\r\n\r\n\r\nFirst line.\r\n\r\nSecond line.\r\n";

        List<Document> sections = parser.parse(raw, "policy.md");

        assertThat(sections).hasSize(1);
        assertThat(sections.getFirst().getText()).isEqualTo("""
                # Policy

                First line.

                Second line.""");
        assertThat(sections.getFirst().getMetadata())
                .containsEntry("source", "policy.md")
                .containsEntry("section", "Policy");
    }

    @Test
    void parse_blankOrFrontmatterOnly_returnsEmptyList() {
        String frontmatterOnly = """
                ---
                title: Empty
                ---
                
                """;

        assertThat(parser.parse(null, "empty.md")).isEmpty();
        assertThat(parser.parse("   \n\t ", "empty.md")).isEmpty();
        assertThat(parser.parse(frontmatterOnly, "empty.md")).isEmpty();
    }

    @Test
    void parse_headingEdgeCasesAndTildeFence_parsesWithoutRegexCorrectly() {
        String raw = """
                # Closing Hashes ##

                ## C# Guide

                ###NoSpaceHeading
                ####### SevenHashes

                ~~~txt
                # Not a heading inside tilde fence
                ~~~
                """;

        List<Document> sections = parser.parse(raw, "edge.md");

        assertThat(sections).hasSize(1);
        assertThat(sections.getFirst().getMetadata())
                .containsEntry("source", "edge.md")
                .containsEntry("section", "Closing Hashes > C# Guide");
        assertThat(sections.getFirst().getText()).contains("###NoSpaceHeading");
        assertThat(sections.getFirst().getText()).contains("####### SevenHashes");
        assertThat(sections.getFirst().getText()).contains("# Not a heading inside tilde fence");
    }
}
