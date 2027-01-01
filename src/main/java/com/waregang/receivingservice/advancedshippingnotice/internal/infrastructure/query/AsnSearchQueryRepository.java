package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.common.utils.CriteriaCursorUtils;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import com.waregang.receivingservice.common.utils.PaginationUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.AdvancedShippingNoticeSpecification.*;

@RequiredArgsConstructor
@Repository
public class AsnSearchQueryRepository {

    private static final String PROP_ARRIVAL_TIMELINE = "arrivalTimeline";
    private static final String PROP_EXPECTED_ARRIVAL = "arrivalTimeline.expected";
    private static final String PROP_STATUS = "status";
    private static final String PROP_VENDOR_NAME = "vendorName";
    private static final String PROP_RECEIVING_MODE = "receivingMode";

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc(PaginationUtils.ID_PROPERTY));

    private static final Sort DEFAULT_CURSOR_SORT = Sort.by(
            Sort.Order.desc(PROP_EXPECTED_ARRIVAL),
            Sort.Order.desc(PaginationUtils.ID_PROPERTY)
    );
    private static final Map<String, Function<String, Comparable<?>>> CURSOR_VALUE_PARSERS = Map.of(
            PaginationUtils.ID_PROPERTY, UUID::fromString,
            PROP_EXPECTED_ARRIVAL, Instant::parse,
            PROP_STATUS, AdvancedShippingNoticeStatus::valueOf,
            PROP_VENDOR_NAME, v -> v,
            PROP_RECEIVING_MODE, ReceivingMode::valueOf
    );
    private static final Map<String, Function<AsnCursorRow, Object>> CURSOR_VALUE_EXTRACTORS = Map.of(
            PaginationUtils.ID_PROPERTY, AsnCursorRow::id,
            PROP_EXPECTED_ARRIVAL, AsnCursorRow::expectedArrivalDate,
            PROP_STATUS, AsnCursorRow::status,
            PROP_VENDOR_NAME, AsnCursorRow::vendorName,
            PROP_RECEIVING_MODE, AsnCursorRow::receivingMode
    );

    private final EntityManager entityManager;

    public CursorPageResponse<AsnSummaryProjection> searchSummariesCursor(
            AsnSearchCriteria criteria,
            Sort sort,
            int limit,
            @Nullable String cursor
    ) {
        Sort effectiveSort = PaginationUtils.withAlignedIdTieBreaker(sort, DEFAULT_CURSOR_SORT);
        String filterHash = buildFilterHash(criteria);
        CursorCodec.DecodedCursor decoded = CursorCodec.decode(cursor, effectiveSort, filterHash, CURSOR_VALUE_PARSERS);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AsnCursorRow> query = cb.createQuery(AsnCursorRow.class);
        Root<AdvancedShippingNoticeJpa> root = query.from(AdvancedShippingNoticeJpa.class);

        Specification<AdvancedShippingNoticeJpa> spec = buildSpecification(criteria);

        query.select(cb.construct(
                AsnCursorRow.class,
                root.get(PaginationUtils.ID_PROPERTY),
                root.get("asnNumber"),
                root.get(PROP_VENDOR_NAME),
                root.get(PROP_STATUS),
                root.get(PROP_ARRIVAL_TIMELINE).get("expected"),
                root.get(PROP_ARRIVAL_TIMELINE).get("actual"),
                root.get(PROP_RECEIVING_MODE)
        ));

        Predicate filterPredicate = spec.toPredicate(root, query, cb);
        Predicate keysetPredicate = CriteriaCursorUtils.buildKeysetPredicate(cb, root, effectiveSort, decoded);
        CriteriaCursorUtils.applyWhere(cb, query, filterPredicate, keysetPredicate);
        query.orderBy(QueryUtils.toOrders(effectiveSort, root, cb));

        List<AsnCursorRow> fetched = entityManager.createQuery(query)
                .setMaxResults(limit + 1)
                .getResultList();

        return PaginationUtils.limitPlusOne(fetched, limit,
                row -> CursorCodec.encode(
                        effectiveSort,
                        filterHash,
                        CriteriaCursorUtils.extractOrderValues(row, effectiveSort, CURSOR_VALUE_EXTRACTORS),
                        row.id()
                )
        ).map(AsnCursorRow::toProjection);
    }

    public Page<AsnSummaryProjection> searchSummaries(AsnSearchCriteria criteria, Pageable pageable) {
        Pageable effectivePageable = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AsnSummaryProjection> query = cb.createQuery(AsnSummaryProjection.class);
        Root<AdvancedShippingNoticeJpa> root = query.from(AdvancedShippingNoticeJpa.class);

        Specification<AdvancedShippingNoticeJpa> spec = buildSpecification(criteria);

        query.select(cb.construct(
                AsnSummaryProjection.class,
                root.get(PaginationUtils.ID_PROPERTY),
                root.get("asnNumber"),
                root.get(PROP_VENDOR_NAME),
                root.get(PROP_STATUS),
                root.get(PROP_ARRIVAL_TIMELINE).get("expected"),
                root.get(PROP_ARRIVAL_TIMELINE).get("actual")
        ));

        Predicate predicate = spec.toPredicate(root, query, cb);
        if (predicate != null) {
            query.where(predicate);
        }

        query.orderBy(QueryUtils.toOrders(effectivePageable.getSort(), root, cb));

        TypedQuery<AsnSummaryProjection> typedQuery = entityManager.createQuery(query);
        if (effectivePageable.isPaged()) {
            typedQuery.setFirstResult((int) effectivePageable.getOffset());
            typedQuery.setMaxResults(effectivePageable.getPageSize());
        }

        List<AsnSummaryProjection> content = typedQuery.getResultList();
        return PageableExecutionUtils.getPage(content, effectivePageable, () -> countMatching(cb, spec));
    }

    private Specification<AdvancedShippingNoticeJpa> buildSpecification(AsnSearchCriteria criteria) {
        return Specification
                .where(expectedArrivalAfter(criteria.fromDate()))
                .and(expectedArrivalBefore(criteria.toDate()))
                .and(hasStatus(criteria.status()))
                .and(hasVendorName(criteria.vendorName()))
                .and(hasWarehouseId(criteria.warehouseId()));
    }

    private long countMatching(CriteriaBuilder cb, Specification<AdvancedShippingNoticeJpa> spec) {
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<AdvancedShippingNoticeJpa> countRoot = countQuery.from(AdvancedShippingNoticeJpa.class);
        countQuery.select(cb.count(countRoot));

        Predicate predicate = spec.toPredicate(countRoot, countQuery, cb);
        if (predicate != null) {
            countQuery.where(predicate);
        }

        return entityManager.createQuery(countQuery).getSingleResult();
    }

    private static String buildFilterHash(AsnSearchCriteria criteria) {
        String normalizedVendor = (criteria.vendorName() == null || criteria.vendorName().isBlank())
                ? null
                : LikePatternUtils.toLowerContainsPattern(criteria.vendorName());
        return CursorCodec.filterHash(
                "asn-search",
                criteria.warehouseId(),
                criteria.fromDate(),
                criteria.toDate(),
                criteria.status(),
                normalizedVendor
        );
    }

    public record AsnCursorRow(
            UUID id,
            String asnNumber,
            String vendorName,
            AdvancedShippingNoticeStatus status,
            Instant expectedArrivalDate,
            Instant actualArrivalDate,
            ReceivingMode receivingMode
    ) {
        AsnSummaryProjection toProjection() {
            return new AsnSummaryProjection(
                    id, asnNumber, vendorName, status, expectedArrivalDate, actualArrivalDate
            );
        }
    }
}
