package com.waregang.receivingservice.common;

import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.utils.PaginationUtils;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaginationUtilsTest {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    @Test
    void withDeterministicSort_unsortedPaged_appliesDefaultSort() {
        Pageable pageable = PageRequest.of(1, 20);

        Pageable result = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        assertThat(result.getPageNumber()).isEqualTo(1);
        assertThat(result.getPageSize()).isEqualTo(20);
        assertThat(result.getSort()).isEqualTo(DEFAULT_SORT);
    }

    @Test
    void withDeterministicSort_sortedWithoutId_appendsIdTieBreaker() {
        Pageable pageable = PageRequest.of(0, 10, Sort.by(Sort.Order.desc("status")));

        Pageable result = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        assertThat(result.getSort()).containsExactly(
                Sort.Order.desc("status"),
                Sort.Order.asc("id")
        );
    }

    @Test
    void withDeterministicSort_sortedWithId_preservesRequestedOrderWithoutDuplicateId() {
        Sort requested = Sort.by(Sort.Order.desc("id"));
        Pageable pageable = PageRequest.of(0, 10, requested);

        Pageable result = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        assertThat(result.getSort()).containsExactly(Sort.Order.desc("id"));
    }

    @Test
    void withDeterministicSort_unpagedUnsorted_returnsUnpagedWithDefaultSort() {
        Pageable result = PaginationUtils.withDeterministicSort(Pageable.unpaged(), DEFAULT_SORT);

        assertThat(result.isUnpaged()).isTrue();
        assertThat(result.getSort()).isEqualTo(DEFAULT_SORT);
    }

    @Test
    void withAlignedIdTieBreaker_unsorted_usesDefaultSortWithAlignedDirection() {
        Sort result = PaginationUtils.withAlignedIdTieBreaker(Sort.unsorted(), DEFAULT_SORT);

        assertThat(result).isEqualTo(DEFAULT_SORT);
    }

    @Test
    void withAlignedIdTieBreaker_descPrimarySortWithoutId_appendsIdDesc() {
        Sort requested = Sort.by(Sort.Order.desc("expectedArrivalDate"));

        Sort result = PaginationUtils.withAlignedIdTieBreaker(requested, DEFAULT_SORT);

        assertThat(result).containsExactly(
                Sort.Order.desc("expectedArrivalDate"),
                Sort.Order.desc("id")
        );
    }

    @Test
    void withAlignedIdTieBreaker_ascPrimarySortWithoutId_appendsIdAsc() {
        Sort requested = Sort.by(Sort.Order.asc("lpn"));

        Sort result = PaginationUtils.withAlignedIdTieBreaker(requested, DEFAULT_SORT);

        assertThat(result).containsExactly(
                Sort.Order.asc("lpn"),
                Sort.Order.asc("id")
        );
    }

    @Test
    void withAlignedIdTieBreaker_alreadyContainsId_preservesRequestedOrder() {
        Sort requested = Sort.by(Sort.Order.desc("id"));

        Sort result = PaginationUtils.withAlignedIdTieBreaker(requested, DEFAULT_SORT);

        assertThat(result).containsExactly(Sort.Order.desc("id"));
    }

    @Test
    void limitPlusOne_emptyOrSmallerOrEqualToLimit_returnsHasNextFalseAndNullCursor() {
        CursorPageResponse<String> emptyPage = PaginationUtils.limitPlusOne(List.of(), 3, s -> "cursor-" + s);
        CursorPageResponse<String> partialPage = PaginationUtils.limitPlusOne(List.of("a", "b"), 3, s -> "cursor-" + s);
        CursorPageResponse<String> exactPage = PaginationUtils.limitPlusOne(List.of("a", "b", "c"), 3, s -> "cursor-" + s);

        assertThat(emptyPage.content()).isEmpty();
        assertThat(emptyPage.hasNext()).isFalse();
        assertThat(emptyPage.nextCursor()).isNull();
        assertThat(emptyPage.size()).isEqualTo(3);

        assertThat(partialPage.content()).containsExactly("a", "b");
        assertThat(partialPage.hasNext()).isFalse();
        assertThat(partialPage.nextCursor()).isNull();

        assertThat(exactPage.content()).containsExactly("a", "b", "c");
        assertThat(exactPage.hasNext()).isFalse();
        assertThat(exactPage.nextCursor()).isNull();
    }

    @Test
    void limitPlusOne_limitPlusOneItems_trimsToLimitAndEncodesLastElementCursor() {
        CursorPageResponse<String> result = PaginationUtils.limitPlusOne(
                List.of("a", "b", "c", "d"),
                3,
                s -> "cursor-" + s
        );

        assertThat(result.content()).containsExactly("a", "b", "c");
        assertThat(result.hasNext()).isTrue();
        assertThat(result.nextCursor()).isEqualTo("cursor-c");
        assertThat(result.size()).isEqualTo(3);
    }

    @Test
    void withTieBreakers_nullRequestedSort_usesDefaultSort() {
        Sort detResult = PaginationUtils.withDeterministicTieBreaker(null, Sort.by(Sort.Order.desc("createdAt")));
        Sort alignedResult = PaginationUtils.withAlignedIdTieBreaker(null, DEFAULT_SORT);

        assertThat(detResult).containsExactly(Sort.Order.desc("createdAt"), Sort.Order.asc("id"));
        assertThat(alignedResult).isEqualTo(DEFAULT_SORT);
    }

    @Test
    void limitPlusOne_invalidLimit_throwsIllegalArgument() {
        List<String> rows = List.of();
        assertThatThrownBy(() -> PaginationUtils.limitPlusOne(rows, 0, s -> s))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
