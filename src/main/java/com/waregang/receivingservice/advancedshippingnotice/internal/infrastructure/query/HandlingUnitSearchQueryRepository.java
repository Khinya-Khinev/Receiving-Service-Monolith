package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.utils.CriteriaCursorUtils;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import com.waregang.receivingservice.common.utils.PaginationUtils;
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
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification.hasAsnId;
import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification.hasParentLpn;
import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification.hasType;

@RequiredArgsConstructor
@Repository
public class HandlingUnitSearchQueryRepository {

    private static final String PROP_LPN = "lpn";
    private static final String PROP_TYPE = "type";

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc(PROP_LPN),
            Sort.Order.asc(PaginationUtils.ID_PROPERTY)
    );
    private static final Map<String, Function<String, Comparable<?>>> CURSOR_VALUE_PARSERS = Map.of(
            PaginationUtils.ID_PROPERTY, UUID::fromString,
            PROP_LPN, v -> v,
            PROP_TYPE, HandlingUnitType::valueOf
    );
    private static final Map<String, Function<AsnUnitProjection, Object>> CURSOR_VALUE_EXTRACTORS = Map.of(
            PaginationUtils.ID_PROPERTY, AsnUnitProjection::id,
            PROP_LPN, AsnUnitProjection::lpn,
            PROP_TYPE, AsnUnitProjection::type
    );

    private final EntityManager entityManager;

    public CursorPageResponse<AsnUnitProjection> searchUnitsCursor(
            UUID asnId,
            AsnUnitSearchCriteria criteria,
            Sort sort,
            int limit,
            @Nullable String cursor
    ) {
        Sort effectiveSort = PaginationUtils.withAlignedIdTieBreaker(sort, DEFAULT_SORT);
        String filterHash = buildFilterHash(asnId, criteria);
        CursorCodec.DecodedCursor decoded = CursorCodec.decode(cursor, effectiveSort, filterHash, CURSOR_VALUE_PARSERS);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AsnUnitProjection> query = cb.createQuery(AsnUnitProjection.class);
        Root<HandlingUnitJpa> root = query.from(HandlingUnitJpa.class);
        Join<HandlingUnitJpa, HandlingUnitJpa> parent = root.join("parentUnit", JoinType.LEFT);

        Specification<HandlingUnitJpa> spec = buildSpecification(asnId, criteria);

        query.select(cb.construct(
                AsnUnitProjection.class,
                root.get(PaginationUtils.ID_PROPERTY),
                root.get(PROP_TYPE),
                root.get(PROP_LPN),
                parent.get(PROP_LPN)
        ));

        Predicate filterPredicate = spec.toPredicate(root, query, cb);
        Predicate keysetPredicate = CriteriaCursorUtils.buildKeysetPredicate(cb, root, effectiveSort, decoded);
        CriteriaCursorUtils.applyWhere(cb, query, filterPredicate, keysetPredicate);
        query.orderBy(QueryUtils.toOrders(effectiveSort, root, cb));

        List<AsnUnitProjection> fetched = entityManager.createQuery(query)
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

    private Specification<HandlingUnitJpa> buildSpecification(UUID asnId, AsnUnitSearchCriteria criteria) {
        return Specification
                .where(hasAsnId(asnId))
                .and(hasType(criteria.type()))
                .and(hasParentLpn(criteria.parentLpn()));
    }

    private static String buildFilterHash(UUID asnId, AsnUnitSearchCriteria criteria) {
        String parentLpn = criteria.parentLpn();
        String normalizedParentLpn = (parentLpn == null || parentLpn.isBlank())
                ? null
                : LikePatternUtils.toLowerContainsPattern(parentLpn);
        return CursorCodec.filterHash("asn-units", asnId, criteria.type(), normalizedParentLpn);
    }
}
