package com.waregang.receivingservice.common.utils;

import com.waregang.receivingservice.common.model.CursorPageResponse;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.function.Function;

/**
 * Ensures deterministic pagination ordering by applying default sort orders and appending an {@code id} tie-breaker,
 * plus shared helpers for keyset/cursor pagination.
 */
@UtilityClass
public class PaginationUtils {

    public static final String ID_PROPERTY = "id";

    /**
     * Returns a {@link Sort} guaranteed to end with a unique {@code id} tie-breaker,
     * falling back to {@code defaultSort} when {@code requestedSort} is unsorted.
     */
    public static Sort withDeterministicTieBreaker(@Nullable Sort requestedSort, Sort defaultSort) {
        if (requestedSort == null || requestedSort.isUnsorted()) {
            return appendIdIfMissing(defaultSort, Sort.Direction.ASC);
        }
        return appendIdIfMissing(requestedSort, Sort.Direction.ASC);
    }

    /**
     * Returns a {@link Sort} ending with an {@code id} tie-breaker whose direction matches the primary sort order
     * so keyset queries can scan composite B-tree indexes in a single direction.
     */
    public static Sort withAlignedIdTieBreaker(@Nullable Sort requestedSort, Sort defaultSort) {
        if (requestedSort == null || requestedSort.isUnsorted()) {
            Sort.Direction defaultDirection = primaryDirection(defaultSort);
            return appendIdIfMissing(defaultSort, defaultDirection);
        }
        Sort.Direction tieDirection = primaryDirection(requestedSort);
        return appendIdIfMissing(requestedSort, tieDirection);
    }

    /**
     * Trims a {@code limit + 1} query result into a {@link CursorPageResponse} without executing a count query.
     */
    public static <T> CursorPageResponse<T> limitPlusOne(
            List<T> fetchedRows,
            int limit,
            Function<T, String> cursorEncoder
    ) {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be at least 1");
        }
        boolean hasNext = fetchedRows.size() > limit;
        List<T> pageContent = List.copyOf(hasNext ? fetchedRows.subList(0, limit) : fetchedRows);
        String nextCursor = hasNext ? cursorEncoder.apply(pageContent.getLast()) : null;
        return new CursorPageResponse<>(pageContent, nextCursor, hasNext, limit);
    }

    /**
     * Returns a {@link Pageable} with identical paging bounds and a deterministic {@link Sort}.
     */
    public static Pageable withDeterministicSort(Pageable pageable, Sort defaultSort) {
        Sort effectiveSort = withDeterministicTieBreaker(pageable.getSort(), defaultSort);
        if (pageable.isUnpaged()) {
            return Pageable.unpaged(effectiveSort);
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), effectiveSort);
    }

    private static Sort.Direction primaryDirection(Sort sort) {
        return sort.stream()
                .findFirst()
                .map(Sort.Order::getDirection)
                .orElse(Sort.Direction.ASC);
    }

    private static Sort appendIdIfMissing(Sort sort, Sort.Direction tieDirection) {
        if (sort.getOrderFor(ID_PROPERTY) != null) {
            return sort;
        }
        return sort.and(Sort.by(new Sort.Order(tieDirection, ID_PROPERTY)));
    }
}
