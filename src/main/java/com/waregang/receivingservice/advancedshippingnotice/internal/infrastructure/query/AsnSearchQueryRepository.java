package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.common.utils.PaginationUtils;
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

import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.AdvancedShippingNoticeSpecification.*;

@RequiredArgsConstructor
@Repository
public class AsnSearchQueryRepository {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc(PaginationUtils.ID_PROPERTY));

    private final EntityManager entityManager;

    public Page<AsnSummaryProjection> searchSummaries(AsnSearchCriteria criteria, Pageable pageable) {
        Pageable effectivePageable = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AsnSummaryProjection> query = cb.createQuery(AsnSummaryProjection.class);
        Root<AdvancedShippingNoticeJpa> root = query.from(AdvancedShippingNoticeJpa.class);

        Specification<AdvancedShippingNoticeJpa> spec = buildSpecification(criteria);

        query.select(cb.construct(
                AsnSummaryProjection.class,
                root.get("id"),
                root.get("asnNumber"),
                root.get("vendorName"),
                root.get("status"),
                root.get("arrivalTimeline").get("expected"),
                root.get("arrivalTimeline").get("actual")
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
}
