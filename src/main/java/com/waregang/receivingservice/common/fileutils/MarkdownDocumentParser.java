package com.waregang.receivingservice.common.fileutils;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Simple section-aware Markdown parser for warehouse rules and regulations.
 *
 * <p>Strips optional YAML frontmatter into metadata, ignores {@code #} lines inside
 * fenced code blocks, and groups cohesive Markdown content by heading hierarchy so
 * downstream token splitting can preserve overlap across rules.
 */
@Component
public class MarkdownDocumentParser {

    private static final int MAX_HEADING_LEVEL = 6;
    private static final int MIN_FENCE_LENGTH = 3;
    private static final int MAX_CONSECUTIVE_NEWLINES = 2;
    private static final String DEFAULT_SECTION = "General";

    public List<Document> parse(String rawMarkdown, String sourceFilename) {
        if (rawMarkdown == null || rawMarkdown.isBlank())
            return List.of();

        String normalized = normalizeLineEndings(stripUtf8Bom(rawMarkdown));
        ParsedFrontmatter parsed = extractFrontmatter(normalized);

        if (parsed.body().isBlank())
            return List.of();


        ParseState state = new ParseState(parsed.metadata(), sourceFilename);
        for (String line : parsed.body().split("\n", -1)) {
            state.processLine(line);
        }
        state.flushIfNeeded();

        return List.copyOf(state.sections);
    }

    private static final class ParseState {

        private final Map<String, Object> frontmatterMetadata;
        private final String sourceFilename;
        private final List<Document> sections = new ArrayList<>();
        private final String[] headings = new String[MAX_HEADING_LEVEL];
        private final StringBuilder currentContent = new StringBuilder();
        private boolean hasBodyLines;
        private char activeFenceChar;
        private int activeFenceLength;

        private ParseState(Map<String, Object> frontmatterMetadata, String sourceFilename) {
            this.frontmatterMetadata = frontmatterMetadata;
            this.sourceFilename = sourceFilename;
        }

        private void processLine(String line) {
            FenceMarker fence = parseFenceMarker(line.trim());
            if (fence != null) {
                handleFenceLine(line, fence);
                return;
            }

            if (activeFenceChar == 0) {
                Heading heading = parseAtxHeading(line);
                if (heading != null) {
                    handleHeadingLine(line, heading);
                    return;
                }
            }

            appendLine(line);
            if (!line.isBlank()) hasBodyLines = true;
        }

        private void handleFenceLine(String line, FenceMarker fence) {
            if (activeFenceChar == 0) {
                activeFenceChar = fence.ch();
                activeFenceLength = fence.length();
            } else if (fence.ch() == activeFenceChar && fence.length() >= activeFenceLength) {
                activeFenceChar = 0;
                activeFenceLength = 0;
            }
            appendLine(line);
            hasBodyLines = true;
        }

        private void handleHeadingLine(String line, Heading heading) {
            flushIfNeeded();
            currentContent.setLength(0);
            hasBodyLines = false;
            updateHeadingHierarchy(heading.level(), heading.text());
            appendLine(line.trim());
        }

        private void flushIfNeeded() {
            if (hasBodyLines) addSection();
        }

        private void addSection() {
            String cleanContent = collapseBlankLines(currentContent.toString().trim());
            if (cleanContent.isBlank()) return;


            Map<String, Object> metadata = new LinkedHashMap<>(frontmatterMetadata);
            metadata.put("source", sourceFilename);
            metadata.put("section", buildBreadcrumb());

            sections.add(Document.builder()
                    .text(cleanContent)
                    .metadata(metadata)
                    .build());
        }

        private void updateHeadingHierarchy(int level, String headingText) {
            headings[level - 1] = headingText;
            for (int i = level; i < MAX_HEADING_LEVEL; i++)
                headings[i] = null;
        }

        private String buildBreadcrumb() {
            List<String> active = new ArrayList<>(MAX_HEADING_LEVEL);
            for (String heading : headings) {
                if (heading != null && !heading.isBlank())
                    active.add(heading);
            }
            return active.isEmpty() ? DEFAULT_SECTION : String.join(" > ", active);
        }

        private void appendLine(String line) {
            if (!currentContent.isEmpty())
                currentContent.append('\n');

            currentContent.append(line);
        }

        private static FenceMarker parseFenceMarker(String trimmedLine) {
            if (trimmedLine.length() < MIN_FENCE_LENGTH)
                return null;

            char firstChar = trimmedLine.charAt(0);
            if (firstChar != '`' && firstChar != '~')
                return null;

            int length = countLeadingChar(trimmedLine, firstChar);
            return length >= MIN_FENCE_LENGTH ? new FenceMarker(firstChar, length) : null;
        }

        private static Heading parseAtxHeading(String line) {
            int level = countLeadingChar(line, '#');
            if (level == 0 || level > MAX_HEADING_LEVEL)
                return null;

            if (level >= line.length() || !Character.isWhitespace(line.charAt(level)))
                return null;

            String text = stripClosingHashes(line.substring(level).trim());
            return text.isEmpty() ? null : new Heading(level, text);
        }

        private static String stripClosingHashes(String text) {
            int end = text.length();

            while (end > 0 && text.charAt(end - 1) == '#') end--;

            if (end == 0) return "";

            if (end < text.length() && Character.isWhitespace(text.charAt(end - 1)))
                return text.substring(0, end).trim();

            return text;
        }

        private static int countLeadingChar(String text, char target) {
            int count = 0;
            while (count < text.length() && text.charAt(count) == target)
                count++;

            return count;
        }

        private static String collapseBlankLines(String text) {
            StringBuilder result = new StringBuilder(text.length());
            int consecutiveNewlines = 0;
            for (int i = 0; i < text.length(); i++) {
                char ch = text.charAt(i);
                if (ch == '\n') {
                    consecutiveNewlines++;
                    if (consecutiveNewlines <= MAX_CONSECUTIVE_NEWLINES)
                        result.append(ch);
                } else {
                    consecutiveNewlines = 0;
                    result.append(ch);
                }
            }
            return result.toString();
        }
    }

    private static String stripUtf8Bom(String text) {
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static String normalizeLineEndings(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static ParsedFrontmatter extractFrontmatter(String text) {
        if (!text.startsWith("---\n"))
            return new ParsedFrontmatter(Map.of(), text);


        int closingIndex = text.indexOf("\n---", 4);
        if (closingIndex < 0)
            return new ParsedFrontmatter(Map.of(), text);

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

    private record FenceMarker(char ch, int length) {}

    private record Heading(int level, String text) {}

    private record ParsedFrontmatter(Map<String, Object> metadata, String body) {}
}
