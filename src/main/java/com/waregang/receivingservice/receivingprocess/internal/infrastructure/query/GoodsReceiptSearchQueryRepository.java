package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.common.utils.CriteriaCursorUtils;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.common.utils.PaginationUtils;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification.hasStatus;
import static com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification.hasWarehouseId;

@RequiredArgsConstructor
@Repository
public class GoodsReceiptSearchQueryRepository {

    private static final String PROP_STATUS = "status";
    private static final String PROP_WAREHOUSE_ID = "warehouseId";
    private static final String PROP_GATE_NUMBER = "gateNumber";
    private static final String PROP_RECEIVING_MODE = "receivingMode";

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc(PaginationUtils.ID_PROPERTY));
    private static final Map<String, Function<String, Comparable<?>>> CURSOR_VALUE_PARSERS = Map.of(
            PaginationUtils.ID_PROPERTY, UUID::fromString,
            PROP_STATUS, GoodsReceiptStatus::valueOf,
            PROP_WAREHOUSE_ID, v -> v,
            PROP_GATE_NUMBER, v -> v,
            PROP_RECEIVING_MODE, ReceivingMode::valueOf
    );
    private static final Map<String, Function<GoodsReceiptSummaryProjection, Object>> CURSOR_VALUE_EXTRACTORS = Map.of(
            PaginationUtils.ID_PROPERTY, GoodsReceiptSummaryProjection::id,
            PROP_STATUS, GoodsReceiptSummaryProjection::status,
            PROP_WAREHOUSE_ID, GoodsReceiptSummaryProjection::warehouseId,
            PROP_GATE_NUMBER, GoodsReceiptSummaryProjection::gateNumber,
            PROP_RECEIVING_MODE, GoodsReceiptSummaryProjection::receivingMode
    );

    private final EntityManager entityManager;

    public CursorPageResponse<GoodsReceiptSummaryProjection> searchSummariesCursor(
            GoodsReceiptSearchCriteria criteria,
            Sort sort,
            int limit,
            @Nullable String cursor
    ) {
        Sort effectiveSort = PaginationUtils.withAlignedIdTieBreaker(sort, DEFAULT_SORT);
        String filterHash = buildFilterHash(criteria);
        CursorCodec.DecodedCursor decoded = CursorCodec.decode(cursor, effectiveSort, filterHash, CURSOR_VALUE_PARSERS);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<GoodsReceiptSummaryProjection> query = cb.createQuery(GoodsReceiptSummaryProjection.class);
        Root<GoodsReceiptJpa> root = query.from(GoodsReceiptJpa.class);

        Specification<GoodsReceiptJpa> spec = buildSpecification(criteria);

        query.select(cb.construct(
                GoodsReceiptSummaryProjection.class,
                root.get(PaginationUtils.ID_PROPERTY),
                root.get(PROP_STATUS),
                root.get(PROP_WAREHOUSE_ID),
                root.get(PROP_GATE_NUMBER),
                root.get("managerId"),
                root.get(PROP_RECEIVING_MODE),
                root.get("asnId")
        ));

        Predicate filterPredicate = spec.toPredicate(root, query, cb);
        Predicate keysetPredicate = CriteriaCursorUtils.buildKeysetPredicate(cb, root, effectiveSort, decoded);
        CriteriaCursorUtils.applyWhere(cb, query, filterPredicate, keysetPredicate);
        query.orderBy(QueryUtils.toOrders(effectiveSort, root, cb));

        List<GoodsReceiptSummaryProjection> fetched = entityManager.createQuery(query)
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

    public Page<GoodsReceiptSummaryProjection> searchSummaries(
            GoodsReceiptSearchCriteria criteria,
            Pageable pageable
    ) {
        Pageable effectivePageable = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<GoodsReceiptSummaryProjection> query = cb.createQuery(GoodsReceiptSummaryProjection.class);
        Root<GoodsReceiptJpa> root = query.from(GoodsReceiptJpa.class);

        Specification<GoodsReceiptJpa> spec = buildSpecification(criteria);

        query.select(cb.construct(
                GoodsReceiptSummaryProjection.class,
                root.get(PaginationUtils.ID_PROPERTY),
                root.get(PROP_STATUS),
                root.get(PROP_WAREHOUSE_ID),
                root.get(PROP_GATE_NUMBER),
                root.get("managerId"),
                root.get(PROP_RECEIVING_MODE),
                root.get("asnId")
        ));

        Predicate predicate = spec.toPredicate(root, query, cb);
        if (predicate != null) {
            query.where(predicate);
        }

        query.orderBy(QueryUtils.toOrders(effectivePageable.getSort(), root, cb));

        TypedQuery<GoodsReceiptSummaryProjection> typedQuery = entityManager.createQuery(query);
        if (effectivePageable.isPaged()) {
            typedQuery.setFirstResult((int) effectivePageable.getOffset());
            typedQuery.setMaxResults(effectivePageable.getPageSize());
        }

        List<GoodsReceiptSummaryProjection> content = typedQuery.getResultList();
        return PageableExecutionUtils.getPage(content, effectivePageable, () -> countMatching(cb, spec));
    }

    private Specification<GoodsReceiptJpa> buildSpecification(GoodsReceiptSearchCriteria criteria) {
        return Specification
                .where(hasStatus(criteria.status()))
                .and(hasWarehouseId(criteria.warehouseId()));
    }

    private long countMatching(CriteriaBuilder cb, Specification<GoodsReceiptJpa> spec) {
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<GoodsReceiptJpa> countRoot = countQuery.from(GoodsReceiptJpa.class);
        countQuery.select(cb.count(countRoot));

        Predicate predicate = spec.toPredicate(countRoot, countQuery, cb);
        if (predicate != null) {
            countQuery.where(predicate);
        }

        return entityManager.createQuery(countQuery).getSingleResult();
    }

    private static String buildFilterHash(GoodsReceiptSearchCriteria criteria) {
        return CursorCodec.filterHash("goods-receipt-search", criteria.warehouseId(), criteria.status());
    }
}
