package com.waregang.receivingservice.common.utils;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Shared JPA Criteria helpers for lexicographic tuple keyset predicates and value extraction.
 */
@UtilityClass
public class CriteriaCursorUtils {

    public static Path<Object> resolvePath(Root<?> root, String property) {
        String[] segments = property.split("\\.");
        Path<Object> current = root.get(segments[0]);
        for (int i = 1; i < segments.length; i++) {
            current = current.get(segments[i]);
        }
        return current;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static @Nullable Predicate buildKeysetPredicate(
            CriteriaBuilder cb,
            Root<?> root,
            Sort effectiveSort,
            CursorCodec.@Nullable DecodedCursor cursor
    ) {
        if (cursor == null) {
            return null;
        }

        List<Sort.Order> orders = effectiveSort.toList();
        List<Comparable<?>> values = cursor.values();
        if (orders.size() != values.size()) {
            throw new IllegalArgumentException("Cursor values size does not match sort order count");
        }

        List<Predicate> branches = new ArrayList<>(orders.size());
        for (int i = 0; i < orders.size(); i++) {
            List<Predicate> prefixEquals = new ArrayList<>(i + 1);
            for (int j = 0; j < i; j++) {
                prefixEquals.add(buildPrefixPredicate(cb, root, orders.get(j), values.get(j)));
            }

            Sort.Order order = orders.get(i);
            Expression sortExpr = sortExpression(cb, root, order);
            Comparable boundValue = normalizeBoundValue(order, values.get(i));
            prefixEquals.add(buildStrictComparison(cb, sortExpr, order, boundValue));

            branches.add(combineWithAnd(cb, prefixEquals));
        }

        return combineWithOr(cb, branches);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate buildPrefixPredicate(
            CriteriaBuilder cb,
            Root<?> root,
            Sort.Order order,
            Comparable value
    ) {
        Expression expr = sortExpression(cb, root, order);
        if (value == null) {
            return cb.isNull(expr);
        }
        return cb.equal(expr, normalizeBoundValue(order, value));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparable normalizeBoundValue(Sort.Order order, Comparable value) {
        if (order.isIgnoreCase() && value instanceof String s) {
            return s.toLowerCase(java.util.Locale.ROOT);
        }
        return value;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Predicate buildStrictComparison(
            CriteriaBuilder cb,
            Expression sortExpr,
            Sort.Order order,
            Comparable boundValue
    ) {
        // Match PostgreSQL default null ordering: ASC -> NULLS LAST, DESC -> NULLS FIRST.
        if (order.isAscending()) {
            return boundValue == null
                    ? cb.disjunction()
                    : cb.or(cb.greaterThan(sortExpr, boundValue), cb.isNull(sortExpr));
        }
        return boundValue == null
                ? cb.isNotNull(sortExpr)
                : cb.lessThan(sortExpr, boundValue);
    }

    private static Predicate combineWithAnd(CriteriaBuilder cb, List<Predicate> predicates) {
        return predicates.size() == 1
                ? predicates.getFirst()
                : cb.and(predicates.toArray(Predicate[]::new));
    }

    private static Predicate combineWithOr(CriteriaBuilder cb, List<Predicate> predicates) {
        return predicates.size() == 1
                ? predicates.getFirst()
                : cb.or(predicates.toArray(Predicate[]::new));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Expression sortExpression(CriteriaBuilder cb, Root<?> root, Sort.Order order) {
        Path<Object> path = resolvePath(root, order.getProperty());
        return order.isIgnoreCase() ? cb.lower((Expression) path) : path;
    }

    public static void applyWhere(CriteriaBuilder cb, CriteriaQuery<?> query, @Nullable Predicate... predicates) {
        Predicate[] nonNull = Arrays.stream(predicates)
                .filter(Objects::nonNull)
                .toArray(Predicate[]::new);
        if (nonNull.length == 1) {
            query.where(nonNull[0]);
        } else if (nonNull.length > 1) {
            query.where(cb.and(nonNull));
        }
    }

    public static <T> List<Object> extractOrderValues(
            T row,
            Sort effectiveSort,
            Map<String, Function<T, Object>> propertyExtractors
    ) {
        return effectiveSort.stream()
                .map(order -> {
                    Function<T, Object> extractor = propertyExtractors.get(order.getProperty());
                    if (extractor == null) {
                        throw new IllegalArgumentException("Unsupported cursor sort property: " + order.getProperty());
                    }
                    return extractor.apply(row);
                })
                .toList();
    }
}
