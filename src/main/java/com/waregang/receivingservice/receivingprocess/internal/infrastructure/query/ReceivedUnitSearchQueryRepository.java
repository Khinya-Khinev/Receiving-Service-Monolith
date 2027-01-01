package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.utils.CriteriaCursorUtils;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import com.waregang.receivingservice.common.utils.PaginationUtils;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivedUnitJpa;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@RequiredArgsConstructor
@Repository
public class ReceivedUnitSearchQueryRepository {

    private static final String PROP_LPN = "lpn";

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc(PROP_LPN),
            Sort.Order.asc(PaginationUtils.ID_PROPERTY)
    );
    private static final Map<String, Function<String, Comparable<?>>> CURSOR_VALUE_PARSERS = Map.of(
            PaginationUtils.ID_PROPERTY, UUID::fromString,
            PROP_LPN, v -> v
    );
    private static final Map<String, Function<ReceivedUnitDetailsProjection, Object>> CURSOR_VALUE_EXTRACTORS = Map.of(
            PaginationUtils.ID_PROPERTY, ReceivedUnitDetailsProjection::id,
            PROP_LPN, ReceivedUnitDetailsProjection::lpn
    );

    private final EntityManager entityManager;

    public CursorPageResponse<ReceivedUnitDetailsProjection> searchUnitsCursor(
            UUID receiptId,
            @Nullable String parentLpn,
            Sort sort,
            int limit,
            @Nullable String cursor
    ) {
        Sort effectiveSort = PaginationUtils.withAlignedIdTieBreaker(sort, DEFAULT_SORT);
        String normalizedParentLpn = (parentLpn == null || parentLpn.isBlank())
                ? null
                : LikePatternUtils.toLowerContainsPattern(parentLpn);
        String filterHash = CursorCodec.filterHash("received-units", receiptId, normalizedParentLpn);
        CursorCodec.DecodedCursor decoded = CursorCodec.decode(cursor, effectiveSort, filterHash, CURSOR_VALUE_PARSERS);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<ReceivedUnitDetailsProjection> query = cb.createQuery(ReceivedUnitDetailsProjection.class);
        Root<ReceivedUnitJpa> root = query.from(ReceivedUnitJpa.class);
        Join<ReceivedUnitJpa, ReceivedUnitJpa> parent = root.join(
                "parentUnit",
                normalizedParentLpn != null ? JoinType.INNER : JoinType.LEFT
        );

        query.select(cb.construct(
                ReceivedUnitDetailsProjection.class,
                root.get(PaginationUtils.ID_PROPERTY),
                root.get(PROP_LPN),
                parent.get(PROP_LPN)
        ));

        Predicate receiptPredicate = cb.equal(root.get("receiptId"), receiptId);
        Predicate parentPredicate = normalizedParentLpn != null
                ? cb.like(cb.lower(parent.get(PROP_LPN)), normalizedParentLpn, LikePatternUtils.ESCAPE_CHAR)
                : null;
        Predicate keysetPredicate = CriteriaCursorUtils.buildKeysetPredicate(cb, root, effectiveSort, decoded);
        CriteriaCursorUtils.applyWhere(cb, query, receiptPredicate, parentPredicate, keysetPredicate);
        query.orderBy(QueryUtils.toOrders(effectiveSort, root, cb));

        List<ReceivedUnitDetailsProjection> fetched = entityManager.createQuery(query)
                .setMaxResults(limit + 1)
                .getResultList();

        return PaginationUtils.limitPlusOne(
                fetched,
                limit,
                row -> CursorCodec.encode(
                        effectiveSort,
                        filterHash,
                        CriteriaCursorUtils.extractOrderValues(row, effectiveSort, CURSOR_VALUE_EXTRACTORS),
                        row.id()
                )
        );
    }
}
