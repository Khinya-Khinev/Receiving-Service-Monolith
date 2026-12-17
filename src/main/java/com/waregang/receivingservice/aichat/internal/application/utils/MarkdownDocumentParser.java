package com.waregang.receivingservice.aichat.internal.application.utils;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Simple section-aware Markdown parser for warehouse rules and regulations.
 *
 * <p>Strips optional YAML frontmatter into metadata, ignores {@code #} lines inside
 * fenced code blocks, and groups cohesive Markdown content by heading hierarchy so
 * downstream token splitting can preserve overlap across rules.
 */
@Component
public class MarkdownDocumentParser {

    private static final Pattern ATX_HEADING_PATTERN = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*#*$");
    private static final Pattern FENCE_PATTERN = Pattern.compile("^(`{3,}|~{3,}).*$");
    private static final Pattern MULTIPLE_BLANK_LINES = Pattern.compile("\\n{3,}");
    private static final int MAX_HEADING_LEVEL = 6;
    private static final String DEFAULT_SECTION = "General";

    public List<Document> parse(String rawMarkdown, String sourceFilename) {
        if (rawMarkdown == null || rawMarkdown.isBlank()) {
            return List.of();
        }

        String normalized = normalizeLineEndings(stripUtf8Bom(rawMarkdown));
        ParsedFrontmatter parsed = extractFrontmatter(normalized);
        String body = parsed.body();
        if (body.isBlank()) {
            return List.of();
        }

        List<Document> sections = new ArrayList<>();
        String[] headings = new String[MAX_HEADING_LEVEL];
        StringBuilder currentContent = new StringBuilder();
        boolean hasBodyLines = false;
        String activeFenceChar = null;
        int activeFenceLength = 0;

        String[] lines = body.split("\n", -1);
        for (String line : lines) {
            Matcher fenceMatcher = FENCE_PATTERN.matcher(line.trim());
            if (fenceMatcher.matches()) {
                String marker = fenceMatcher.group(1);
                if (activeFenceChar == null) {
                    activeFenceChar = marker.substring(0, 1);
                    activeFenceLength = marker.length();
                } else if (marker.startsWith(activeFenceChar) && marker.length() >= activeFenceLength) {
                    activeFenceChar = null;
                    activeFenceLength = 0;
                }
                appendLine(currentContent, line);
                hasBodyLines = true;
                continue;
            }

            if (activeFenceChar == null) {
                Matcher headingMatcher = ATX_HEADING_PATTERN.matcher(line);
                if (headingMatcher.matches()) {
                    if (hasBodyLines) {
                        addSection(sections, currentContent, parsed.metadata(), sourceFilename, headings);
                    }
                    currentContent.setLength(0);
                    hasBodyLines = false;

                    int level = headingMatcher.group(1).length();
                    String headingText = headingMatcher.group(2).trim();
                    updateHeadingHierarchy(headings, level, headingText);
                    appendLine(currentContent, line.trim());
                    continue;
                }
            }

            appendLine(currentContent, line);
            if (!line.isBlank()) {
                hasBodyLines = true;
            }
        }

        if (hasBodyLines) {
            addSection(sections, currentContent, parsed.metadata(), sourceFilename, headings);
        }

        return List.copyOf(sections);
    }

    private static void addSection(
            List<Document> sections,
            StringBuilder rawSectionContent,
            Map<String, Object> frontmatterMetadata,
            String sourceFilename,
            String[] headings
    ) {
        String cleanContent = MULTIPLE_BLANK_LINES
                .matcher(rawSectionContent.toString().trim())
                .replaceAll("\n\n");
        if (cleanContent.isBlank()) {
            return;
        }

        Map<String, Object> metadata = new LinkedHashMap<>(frontmatterMetadata);
        metadata.put("source", sourceFilename);
        metadata.put("section", buildBreadcrumb(headings));

        sections.add(Document.builder()
                .text(cleanContent)
                .metadata(metadata)
                .build());
    }

    private static void updateHeadingHierarchy(String[] headings, int level, String headingText) {
        headings[level - 1] = headingText;
        for (int i = level; i < MAX_HEADING_LEVEL; i++) {
            headings[i] = null;
        }
    }

    private static String buildBreadcrumb(String[] headings) {
        List<String> active = new ArrayList<>(MAX_HEADING_LEVEL);
        for (String heading : headings) {
            if (heading != null && !heading.isBlank()) {
                active.add(heading);
            }
        }
        return active.isEmpty() ? DEFAULT_SECTION : String.join(" > ", active);
    }

    private static void appendLine(StringBuilder builder, String line) {
        if (!builder.isEmpty()) {
            builder.append('\n');
        }
        builder.append(line);
    }

    private static String stripUtf8Bom(String text) {
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static String normalizeLineEndings(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static ParsedFrontmatter extractFrontmatter(String text) {
        if (!text.startsWith("---\n")) {
            return new ParsedFrontmatter(Map.of(), text);
        }

        int closingIndex = text.indexOf("\n---", 4);
        if (closingIndex < 0) {
            return new ParsedFrontmatter(Map.of(), text);
        }

        int afterClosing = closingIndex + 4;
        if (afterClosing < text.length() && text.charAt(afterClosing) != '\n') {
            return new ParsedFrontmatter(Map.of(), text);
        }

        String frontmatterBlock = text.substring(4, closingIndex);
        Map<String, Object> metadata = new LinkedHashMap<>();
        for (String line : frontmatterBlock.split("\n")) {
            int colonIdx = line.indexOf(':');
            if (colonIdx <= 0) {
                continue;
            }
            String key = line.substring(0, colonIdx).trim();
            String value = unquote(line.substring(colonIdx + 1).trim());
            if (!key.isEmpty() && !value.isEmpty()) {
                metadata.put(key, value);
            }
        }

        String remainingBody = afterClosing < text.length()
                ? text.substring(afterClosing + 1)
                : "";
        return new ParsedFrontmatter(metadata, remainingBody);
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private record ParsedFrontmatter(Map<String, Object> metadata, String body) {
    }
}
