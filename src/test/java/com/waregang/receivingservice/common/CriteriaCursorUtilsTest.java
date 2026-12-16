package com.waregang.receivingservice.common;

import com.waregang.receivingservice.common.utils.CriteriaCursorUtils;
import com.waregang.receivingservice.common.utils.CursorCodec;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class CriteriaCursorUtilsTest {

    @Test
    @SuppressWarnings("unchecked")
    void buildKeysetPredicate_mismatchedCursorValueCount_throwsIllegalArgument() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Root<Object> root = mock(Root.class);
        Sort sort = Sort.by(Sort.Order.asc("lpn"), Sort.Order.asc("id"));
        CursorCodec.DecodedCursor decoded = new CursorCodec.DecodedCursor(List.of("LPN-1"), UUID.randomUUID());

        assertThatThrownBy(() -> CriteriaCursorUtils.buildKeysetPredicate(cb, root, sort, decoded))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void applyWhere_allNullPredicates_doesNotTouchQuery() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);

        CriteriaCursorUtils.applyWhere(cb, query, null, null);

        verifyNoInteractions(cb, query);
    }

    @Test
    void extractOrderValues_unsupportedSortProperty_throwsIllegalArgument() {
        Sort sort = Sort.by(Sort.Order.asc("unknown"));
        Map<String, java.util.function.Function<String, Object>> extractors = Map.of("id", s -> s);

        assertThatThrownBy(() -> CriteriaCursorUtils.extractOrderValues("row", sort, extractors))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
