package com.waregang.receivingservice.receivingprocess.internal.infrastructure.query;

import com.waregang.receivingservice.common.utils.PaginationUtils;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

import java.util.List;

import static com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification.hasStatus;
import static com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification.hasWarehouseId;

@RequiredArgsConstructor
@Repository
public class GoodsReceiptSearchQueryRepository {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc(PaginationUtils.ID_PROPERTY));

    private final EntityManager entityManager;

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
                root.get("id"),
                root.get("status"),
                root.get("warehouseId"),
                root.get("gateNumber"),
                root.get("managerId"),
                root.get("receivingMode"),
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
}
