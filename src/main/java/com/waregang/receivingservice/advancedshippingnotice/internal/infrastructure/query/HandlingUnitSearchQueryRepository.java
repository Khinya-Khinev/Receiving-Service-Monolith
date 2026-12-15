package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import com.waregang.receivingservice.common.utils.PaginationUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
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
import java.util.UUID;

import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification.hasAsnId;
import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification.hasParentLpn;
import static com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification.hasType;

@RequiredArgsConstructor
@Repository
public class HandlingUnitSearchQueryRepository {

    private static final Sort DEFAULT_SORT = Sort.by(
            Sort.Order.asc("lpn"),
            Sort.Order.asc(PaginationUtils.ID_PROPERTY)
    );

    private final EntityManager entityManager;

    public Page<AsnUnitProjection> searchUnits(UUID asnId, AsnUnitSearchCriteria criteria, Pageable pageable) {
        Pageable effectivePageable = PaginationUtils.withDeterministicSort(pageable, DEFAULT_SORT);

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<AsnUnitProjection> query = cb.createQuery(AsnUnitProjection.class);
        Root<HandlingUnitJpa> root = query.from(HandlingUnitJpa.class);
        Join<HandlingUnitJpa, HandlingUnitJpa> parent = root.join("parentUnit", JoinType.LEFT);

        Specification<HandlingUnitJpa> spec = buildSpecification(asnId, criteria);

        query.select(cb.construct(
                AsnUnitProjection.class,
                root.get("id"),
                root.get("type"),
                root.get("lpn"),
                parent.get("lpn")
        ));

        Predicate predicate = spec.toPredicate(root, query, cb);
        if (predicate != null) {
            query.where(predicate);
        }

        query.orderBy(QueryUtils.toOrders(effectivePageable.getSort(), root, cb));

        TypedQuery<AsnUnitProjection> typedQuery = entityManager.createQuery(query);
        if (effectivePageable.isPaged()) {
            typedQuery.setFirstResult((int) effectivePageable.getOffset());
            typedQuery.setMaxResults(effectivePageable.getPageSize());
        }

        List<AsnUnitProjection> content = typedQuery.getResultList();
        return PageableExecutionUtils.getPage(content, effectivePageable, () -> countMatching(cb, spec));
    }

    private Specification<HandlingUnitJpa> buildSpecification(UUID asnId, AsnUnitSearchCriteria criteria) {
        return Specification
                .where(hasAsnId(asnId))
                .and(hasType(criteria.type()))
                .and(hasParentLpn(criteria.parentLpn()));
    }

    private long countMatching(CriteriaBuilder cb, Specification<HandlingUnitJpa> spec) {
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<HandlingUnitJpa> countRoot = countQuery.from(HandlingUnitJpa.class);
        countQuery.select(cb.count(countRoot));

        Predicate predicate = spec.toPredicate(countRoot, countQuery, cb);
        if (predicate != null) {
            countQuery.where(predicate);
        }

        return entityManager.createQuery(countQuery).getSingleResult();
    }
}
