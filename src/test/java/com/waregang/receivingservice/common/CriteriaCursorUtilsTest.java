package com.waregang.receivingservice.common;

import com.waregang.receivingservice.common.utils.CriteriaCursorUtils;
import com.waregang.receivingservice.common.utils.CursorCodec;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildKeysetPredicate_ascNullPrefixAndNullBoundWithIgnoreCase_usesIsNullLowerAndDisjunction() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Root<Object> root = mock(Root.class);
        Path<Object> namePath = mock(Path.class);
        Path<Object> idPath = mock(Path.class);
        Expression lowerName = mock(Expression.class);
        Predicate isNullPrefix = mock(Predicate.class);
        Predicate disjunction = mock(Predicate.class);
        Predicate greaterThan = mock(Predicate.class);
        Predicate isNullBound = mock(Predicate.class);
        Predicate ascOr = mock(Predicate.class);
        Predicate combinedAnd = mock(Predicate.class);
        Predicate rootOr = mock(Predicate.class);

        when(root.get("name")).thenReturn(namePath);
        when(root.get("id")).thenReturn(idPath);
        when(cb.lower((Expression) namePath)).thenReturn(lowerName);
        when(cb.isNull(lowerName)).thenReturn(isNullPrefix);
        when(cb.disjunction()).thenReturn(disjunction);
        when(cb.greaterThan(any(Expression.class), any(Comparable.class))).thenReturn(greaterThan);
        when(cb.isNull(idPath)).thenReturn(isNullBound);
        when(cb.or(greaterThan, isNullBound)).thenReturn(ascOr);
        when(cb.and(new Predicate[]{isNullPrefix, ascOr})).thenReturn(combinedAnd);
        when(cb.or(new Predicate[]{disjunction, combinedAnd})).thenReturn(rootOr);

        Sort sort = Sort.by(Sort.Order.asc("name").ignoreCase(), Sort.Order.asc("id"));
        UUID id = UUID.randomUUID();
        CursorCodec.DecodedCursor decoded = new CursorCodec.DecodedCursor(Arrays.asList(null, id), id);

        Predicate result = CriteriaCursorUtils.buildKeysetPredicate(cb, root, sort, decoded);

        assertThat(result).isSameAs(rootOr);
        verify(cb).isNull(lowerName);
        verify(cb).disjunction();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildKeysetPredicate_descNonNullIgnoreCasePrefixAndNullBound_lowercasesAndUsesIsNotNull() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Root<Object> root = mock(Root.class);
        Path<Object> namePath = mock(Path.class);
        Path<Object> idPath = mock(Path.class);
        Expression lowerName = mock(Expression.class);
        Predicate equalPrefix = mock(Predicate.class);
        Predicate lessThan = mock(Predicate.class);
        Predicate isNotNull = mock(Predicate.class);
        Predicate combinedAnd = mock(Predicate.class);
        Predicate rootOr = mock(Predicate.class);

        when(root.get("name")).thenReturn(namePath);
        when(root.get("id")).thenReturn(idPath);
        when(cb.lower((Expression) namePath)).thenReturn(lowerName);
        when(cb.equal(lowerName, "acme")).thenReturn(equalPrefix);
        when(cb.lessThan(lowerName, "acme")).thenReturn(lessThan);
        when(cb.isNotNull(idPath)).thenReturn(isNotNull);
        when(cb.and(new Predicate[]{equalPrefix, isNotNull})).thenReturn(combinedAnd);
        when(cb.or(new Predicate[]{lessThan, combinedAnd})).thenReturn(rootOr);

        Sort sort = Sort.by(Sort.Order.desc("name").ignoreCase(), Sort.Order.desc("id"));
        UUID id = UUID.randomUUID();
        CursorCodec.DecodedCursor decoded = new CursorCodec.DecodedCursor(Arrays.asList("ACME", null), id);

        Predicate result = CriteriaCursorUtils.buildKeysetPredicate(cb, root, sort, decoded);

        assertThat(result).isSameAs(rootOr);
        verify(cb).equal(lowerName, "acme");
        verify(cb).lessThan(lowerName, "acme");
        verify(cb).isNotNull(idPath);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void buildKeysetPredicate_nonStringIgnoreCasePrefix_passesValueUnchanged() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Root<Object> root = mock(Root.class);
        Path<Object> codePath = mock(Path.class);
        Path<Object> idPath = mock(Path.class);
        Expression lowerCode = mock(Expression.class);
        Predicate equalPrefix = mock(Predicate.class);
        Predicate lessThan = mock(Predicate.class);
        Predicate descId = mock(Predicate.class);
        Predicate combinedAnd = mock(Predicate.class);
        Predicate rootOr = mock(Predicate.class);

        UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        when(root.get("code")).thenReturn(codePath);
        when(root.get("id")).thenReturn(idPath);
        when(cb.lower((Expression) codePath)).thenReturn(lowerCode);
        when(cb.equal(lowerCode, 42)).thenReturn(equalPrefix);
        when(cb.lessThan(lowerCode, 42)).thenReturn(lessThan);
        when(cb.lessThan((Expression) idPath, id)).thenReturn(descId);
        when(cb.and(new Predicate[]{equalPrefix, descId})).thenReturn(combinedAnd);
        when(cb.or(new Predicate[]{lessThan, combinedAnd})).thenReturn(rootOr);

        Sort sort = Sort.by(Sort.Order.desc("code").ignoreCase(), Sort.Order.desc("id"));
        CursorCodec.DecodedCursor decoded = new CursorCodec.DecodedCursor(List.of(42, id), id);

        Predicate result = CriteriaCursorUtils.buildKeysetPredicate(cb, root, sort, decoded);

        assertThat(result).isSameAs(rootOr);
        verify(cb).equal(lowerCode, 42);
    }
}
