package com.waregang.receivingservice.advancedshippingnotice.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.AsnSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnSummaryProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CompoundSelection;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;
import jakarta.persistence.criteria.Nulls;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AsnSearchQueryRepositoryTest {

    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private AsnSearchQueryRepository repository;

    @Test
    @SuppressWarnings("unchecked")
    void searchSummaries_pagedSortedWithFilters_appliesOffsetTieBreakerSortAndCountQuery() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<AsnSummaryProjection> query = mock(CriteriaQuery.class);
        CriteriaQuery<Long> countQuery = mock(CriteriaQuery.class);
        Root<AdvancedShippingNoticeJpa> root = mock(Root.class);
        Root<AdvancedShippingNoticeJpa> countRoot = mock(Root.class);
        TypedQuery<AsnSummaryProjection> typedQuery = mock(TypedQuery.class);
        TypedQuery<Long> countTypedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        Path<Object> childPath = mock(Path.class);
        CompoundSelection<AsnSummaryProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Expression<Long> countExpression = mock(Expression.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(AsnSummaryProjection.class)).thenReturn(query);
        when(cb.createQuery(Long.class)).thenReturn(countQuery);
        when(query.from(AdvancedShippingNoticeJpa.class)).thenReturn(root);
        when(countQuery.from(AdvancedShippingNoticeJpa.class)).thenReturn(countRoot);

        doReturn(AdvancedShippingNoticeJpa.class).when(root).getJavaType();
        EntityType<AdvancedShippingNoticeJpa> entityType = mock(EntityType.class);
        SingularAttribute<AdvancedShippingNoticeJpa, String> vendorAttr = mock(SingularAttribute.class);
        SingularAttribute<AdvancedShippingNoticeJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(vendorAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(vendorAttr).when(entityType).getAttribute("vendorName");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(countRoot.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(childPath);
        when(cb.construct(eq(AsnSummaryProjection.class), any(), any(), any(), any(), any(), any())).thenReturn(selection);
        when(cb.conjunction()).thenReturn(predicate);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);
        when(cb.equal(any(), eq(AdvancedShippingNoticeStatus.EXPECTED))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(cb.count(countRoot)).thenReturn(countExpression);

        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(entityManager.createQuery(countQuery)).thenReturn(countTypedQuery);

        AsnSummaryProjection p1 = new AsnSummaryProjection(
                UUID.randomUUID(), "ASN-1", "Acme", AdvancedShippingNoticeStatus.EXPECTED, Instant.now(), null
        );
        AsnSummaryProjection p2 = new AsnSummaryProjection(
                UUID.randomUUID(), "ASN-2", "Acme", AdvancedShippingNoticeStatus.EXPECTED, Instant.now(), null
        );
        when(typedQuery.getResultList()).thenReturn(List.of(p1, p2));
        when(countTypedQuery.getSingleResult()).thenReturn(7L);

        Pageable pageable = PageRequest.of(1, 2, Sort.by("vendorName").ascending());
        AsnSearchCriteria criteria = new AsnSearchCriteria(null, null, AdvancedShippingNoticeStatus.EXPECTED, null, "WH-001");

        Page<AsnSummaryProjection> page = repository.searchSummaries(criteria, pageable);

        assertThat(page.getContent()).containsExactly(p1, p2);
        assertThat(page.getTotalElements()).isEqualTo(7L);
        assertThat(page.getPageable().getSort()).containsExactly(
                Sort.Order.asc("vendorName"),
                Sort.Order.asc("id")
        );
        verify(query).where(predicate);
        ArgumentCaptor<List<Order>> ordersCaptor = ArgumentCaptor.forClass(List.class);
        verify(query).orderBy(ordersCaptor.capture());
        assertThat(ordersCaptor.getValue()).hasSize(2);
        verify(typedQuery).setFirstResult(2);
        verify(typedQuery).setMaxResults(2);
        verify(countQuery).where(predicate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchSummaries_unpagedUnsortedNullPredicate_skipsPaginationAndAppliesDefaultOrdering() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<AsnSummaryProjection> query = mock(CriteriaQuery.class);
        Root<AdvancedShippingNoticeJpa> root = mock(Root.class);
        TypedQuery<AsnSummaryProjection> typedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        Path<Object> childPath = mock(Path.class);
        CompoundSelection<AsnSummaryProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(AsnSummaryProjection.class)).thenReturn(query);
        when(query.from(AdvancedShippingNoticeJpa.class)).thenReturn(root);

        doReturn(AdvancedShippingNoticeJpa.class).when(root).getJavaType();
        EntityType<AdvancedShippingNoticeJpa> entityType = mock(EntityType.class);
        SingularAttribute<AdvancedShippingNoticeJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(idAttr).when(entityType).getAttribute("id");
        doReturn(entityType).when(root).getModel();

        when(root.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(childPath);
        when(cb.construct(eq(AsnSummaryProjection.class), any(), any(), any(), any(), any(), any())).thenReturn(selection);
        when(cb.desc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());

        AsnSearchCriteria criteria = new AsnSearchCriteria(null, null, null, null, null);
        Page<AsnSummaryProjection> page = repository.searchSummaries(criteria, Pageable.unpaged());

        assertThat(page.getContent()).isEmpty();
        assertThat(page.getPageable().getSort()).containsExactly(Sort.Order.desc("id"));
        verify(query, never()).where(any(Predicate.class));
        verify(query).orderBy(any(List.class));
        verify(typedQuery, never()).setFirstResult(any(Integer.class));
        verify(typedQuery, never()).setMaxResults(any(Integer.class));
    }
}
