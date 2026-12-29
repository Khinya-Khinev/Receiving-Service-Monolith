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
                Sort.Order prefixOrder = orders.get(j);
                Expression prefixExpr = sortExpression(cb, root, prefixOrder);
                Comparable prefixValue = values.get(j);
                prefixEquals.add(prefixValue == null
                        ? cb.isNull(prefixExpr)
                        : cb.equal(prefixExpr, prefixOrder.isIgnoreCase() && prefixValue instanceof String s ? s.toLowerCase(java.util.Locale.ROOT) : prefixValue));
            }

            Sort.Order order = orders.get(i);
            Expression sortExpr = sortExpression(cb, root, order);
            Comparable boundValue = values.get(i);
            if (order.isIgnoreCase() && boundValue instanceof String s) {
                boundValue = s.toLowerCase(java.util.Locale.ROOT);
            }
            // Match PostgreSQL default null ordering: ASC -> NULLS LAST, DESC -> NULLS FIRST.
            Predicate strictComparison;
            if (order.isAscending()) {
                strictComparison = boundValue == null
                        ? cb.disjunction()
                        : cb.or(cb.greaterThan(sortExpr, boundValue), cb.isNull(sortExpr));
            } else {
                strictComparison = boundValue == null
                        ? cb.isNotNull(sortExpr)
                        : cb.lessThan(sortExpr, boundValue);
            }
            prefixEquals.add(strictComparison);

            branches.add(prefixEquals.size() == 1
                    ? prefixEquals.getFirst()
                    : cb.and(prefixEquals.toArray(Predicate[]::new)));
        }

        return branches.size() == 1
                ? branches.getFirst()
                : cb.or(branches.toArray(Predicate[]::new));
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
