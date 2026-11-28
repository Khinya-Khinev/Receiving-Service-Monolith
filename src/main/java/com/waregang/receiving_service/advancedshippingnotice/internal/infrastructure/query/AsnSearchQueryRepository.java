package com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receiving_service.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import org.springframework.data.support.PageableExecutionUtils;
import org.springframework.stereotype.Repository;

import java.util.List;

import static com.waregang.receiving_service.advancedshippingnotice.internal.infrastructure.specifications.AdvancedShippingNoticeSpecification.*;

@RequiredArgsConstructor
@Repository
public class AsnSearchQueryRepository {

    private final EntityManager entityManager;

    public Page<AsnSummaryProjection> searchSummaries(AsnSearchCriteria criteria, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        Specification<AdvancedShippingNoticeJpa> spec = buildSpecification(criteria);

        CriteriaQuery<AsnSummaryProjection> query = cb.createQuery(AsnSummaryProjection.class);
        Root<AdvancedShippingNoticeJpa> root = query.from(AdvancedShippingNoticeJpa.class);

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

        if (pageable.getSort().isSorted()) {
            query.orderBy(QueryUtils.toOrders(pageable.getSort(), root, cb));
        }

        TypedQuery<AsnSummaryProjection> typedQuery = entityManager.createQuery(query);
        if (pageable.isPaged()) {
            typedQuery.setFirstResult((int) pageable.getOffset());
            typedQuery.setMaxResults(pageable.getPageSize());
        }

        List<AsnSummaryProjection> content = typedQuery.getResultList();
        return PageableExecutionUtils.getPage(content, pageable, () -> countMatching(cb, spec));
    }

    private Specification<AdvancedShippingNoticeJpa> buildSpecification(AsnSearchCriteria criteria) {
        return Specification
                .where(expectedArrivalAfter(criteria.fromDate()))
                .and(expectedArrivalBefore(criteria.toDate()))
                .and(hasStatus(criteria.status()))
                .and(hasVendorName(criteria.vendorName()));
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
