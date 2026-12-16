package com.waregang.receivingservice.common.model;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/**
 * Cursor-paginated response slice holding page items, an opaque next-page cursor, and requested page size.
 */
public record CursorPageResponse<T>(
        List<T> content,
        @Nullable String nextCursor,
        boolean hasNext,
        int size
) {
    public <R> CursorPageResponse<R> map(Function<T, R> mapper) {
        return new CursorPageResponse<>(
                content.stream().map(mapper).toList(),
                nextCursor,
                hasNext,
                size
        );
    }
}
