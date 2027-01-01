package com.waregang.receivingservice.common.utils;

import lombok.experimental.UtilityClass;

import java.util.Locale;

/**
 * Builds escaped lowercase substring {@code LIKE} patterns compatible with PostgreSQL functional {@code gin_trgm_ops} indexes.
 */
@UtilityClass
public class LikePatternUtils {

    public static final char ESCAPE_CHAR = '\\';

    /**
     * Escapes {@code \}, {@code %}, and {@code _}, lowercases using {@link Locale#ROOT}, and wraps with {@code %...%}.
     */
    public static String toLowerContainsPattern(String rawTerm) {
        StringBuilder escaped = new StringBuilder(rawTerm.length() + 6);
        escaped.append('%');
        String lower = rawTerm.toLowerCase(Locale.ROOT);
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
