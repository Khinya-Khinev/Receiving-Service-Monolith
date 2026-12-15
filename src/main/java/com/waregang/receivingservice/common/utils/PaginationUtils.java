package com.waregang.receivingservice.common.utils;

import lombok.experimental.UtilityClass;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Ensures deterministic pagination ordering by applying default sort orders and appending an {@code id} tie-breaker.
 */
@UtilityClass
public class PaginationUtils {

    public static final String ID_PROPERTY = "id";

    /**
     * Returns a {@link Sort} guaranteed to end with a unique {@code id} tie-breaker,
     * falling back to {@code defaultSort} when {@code requestedSort} is unsorted.
     */
    public static Sort withDeterministicTieBreaker(Sort requestedSort, Sort defaultSort) {
        if (requestedSort == null || requestedSort.isUnsorted()) {
            return appendIdIfMissing(defaultSort);
        }
        return appendIdIfMissing(requestedSort);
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

    private static Sort appendIdIfMissing(Sort sort) {
        if (sort.getOrderFor(ID_PROPERTY) != null) {
            return sort;
        }
        return sort.and(Sort.by(Sort.Order.asc(ID_PROPERTY)));
    }
}
