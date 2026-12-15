package com.waregang.receivingservice.common;

import com.waregang.receivingservice.common.utils.PaginationUtils;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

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
}
