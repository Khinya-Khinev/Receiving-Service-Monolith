package com.waregang.receivingservice.common.utils;

import lombok.experimental.UtilityClass;

import java.util.Locale;

/**
 * Builds escaped lowercase prefix {@code LIKE} patterns compatible with PostgreSQL functional {@code varchar_pattern_ops} indexes.
 */
@UtilityClass
public class LikePatternUtils {

    public static final char ESCAPE_CHAR = '\\';

    /**
     * Escapes {@code \}, {@code %}, and {@code _}, lowercases using {@link Locale#ROOT}, and appends {@code %}.
     */
    public static String toLowerPrefixPattern(String rawPrefix) {
        StringBuilder escaped = new StringBuilder(rawPrefix.length() + 4);
        String lower = rawPrefix.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == ESCAPE_CHAR || c == '%' || c == '_') {
                escaped.append(ESCAPE_CHAR);
            }
            escaped.append(c);
        }
        escaped.append('%');
        return escaped.toString();
    }
}
