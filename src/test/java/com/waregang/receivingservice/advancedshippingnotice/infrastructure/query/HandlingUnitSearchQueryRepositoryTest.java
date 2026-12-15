package com.waregang.receivingservice.advancedshippingnotice.infrastructure.query;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.HandlingUnitSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CompoundSelection;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;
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
class HandlingUnitSearchQueryRepositoryTest {

    @Mock private EntityManager entityManager;

    @InjectMocks private HandlingUnitSearchQueryRepository repository;

    @Test
    @SuppressWarnings("unchecked")
    void searchUnits_pagedSortedWithFilters_appliesOffsetTieBreakerSortAndCountQuery() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<AsnUnitProjection> query = mock(CriteriaQuery.class);
        CriteriaQuery<Long> countQuery = mock(CriteriaQuery.class);
        Root<HandlingUnitJpa> root = mock(Root.class);
        Root<HandlingUnitJpa> countRoot = mock(Root.class);
        Join<HandlingUnitJpa, HandlingUnitJpa> parentJoin = mock(Join.class);
        TypedQuery<AsnUnitProjection> typedQuery = mock(TypedQuery.class);
        TypedQuery<Long> countTypedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        Path<Object> childPath = mock(Path.class);
        CompoundSelection<AsnUnitProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Expression<Long> countExpression = mock(Expression.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(AsnUnitProjection.class)).thenReturn(query);
        when(cb.createQuery(Long.class)).thenReturn(countQuery);
        when(query.from(HandlingUnitJpa.class)).thenReturn(root);
        when(countQuery.from(HandlingUnitJpa.class)).thenReturn(countRoot);
        doReturn(parentJoin).when(root).join("parentUnit", JoinType.LEFT);

        doReturn(HandlingUnitJpa.class).when(root).getJavaType();
        EntityType<HandlingUnitJpa> entityType = mock(EntityType.class);
        SingularAttribute<HandlingUnitJpa, String> lpnAttr = mock(SingularAttribute.class);
        SingularAttribute<HandlingUnitJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(lpnAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(lpnAttr).when(entityType).getAttribute("lpn");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(countRoot.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(childPath);
        when(parentJoin.get(anyString())).thenReturn(childPath);
        UUID asnId = UUID.randomUUID();
        when(cb.construct(eq(AsnUnitProjection.class), any(), any(), any(), any())).thenReturn(selection);
        when(cb.conjunction()).thenReturn(predicate);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);
        when(cb.equal(any(), eq(asnId))).thenReturn(predicate);
        when(cb.equal(any(), eq(HandlingUnitType.PALLET))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(cb.count(countRoot)).thenReturn(countExpression);

        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(entityManager.createQuery(countQuery)).thenReturn(countTypedQuery);

        AsnUnitProjection p1 = new AsnUnitProjection(UUID.randomUUID(), HandlingUnitType.PALLET, "LPN-1", null);
        when(typedQuery.getResultList()).thenReturn(List.of(p1));
        when(countTypedQuery.getSingleResult()).thenReturn(3L);

        Pageable pageable = PageRequest.of(1, 1, Sort.by("lpn").ascending());
        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(HandlingUnitType.PALLET, null);

        Page<AsnUnitProjection> page = repository.searchUnits(asnId, criteria, pageable);

        assertThat(page.getContent()).containsExactly(p1);
        assertThat(page.getTotalElements()).isEqualTo(3L);
        assertThat(page.getPageable().getSort()).containsExactly(Sort.Order.asc("lpn"), Sort.Order.asc("id"));
        verify(query).where(predicate);
        ArgumentCaptor<List<Order>> ordersCaptor = ArgumentCaptor.forClass(List.class);
        verify(query).orderBy(ordersCaptor.capture());
        assertThat(ordersCaptor.getValue()).hasSize(2);
        verify(typedQuery).setFirstResult(1);
        verify(typedQuery).setMaxResults(1);
        verify(countQuery).where(predicate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchUnits_unpagedUnsorted_skipsPaginationAndAppliesDefaultOrdering() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<AsnUnitProjection> query = mock(CriteriaQuery.class);
        Root<HandlingUnitJpa> root = mock(Root.class);
        Join<HandlingUnitJpa, HandlingUnitJpa> parentJoin = mock(Join.class);
        TypedQuery<AsnUnitProjection> typedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        Path<Object> childPath = mock(Path.class);
        CompoundSelection<AsnUnitProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(AsnUnitProjection.class)).thenReturn(query);
        when(query.from(HandlingUnitJpa.class)).thenReturn(root);
        doReturn(parentJoin).when(root).join("parentUnit", JoinType.LEFT);
        doReturn(HandlingUnitJpa.class).when(root).getJavaType();
        EntityType<HandlingUnitJpa> entityType = mock(EntityType.class);
        SingularAttribute<HandlingUnitJpa, String> lpnAttr = mock(SingularAttribute.class);
        SingularAttribute<HandlingUnitJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(lpnAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(lpnAttr).when(entityType).getAttribute("lpn");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(childPath);
        when(parentJoin.get(anyString())).thenReturn(childPath);
        UUID asnId = UUID.randomUUID();
        when(cb.construct(eq(AsnUnitProjection.class), any(), any(), any(), any())).thenReturn(selection);
        when(cb.conjunction()).thenReturn(predicate);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);
        when(cb.equal(any(), eq(asnId))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());

        Page<AsnUnitProjection> page = repository.searchUnits(
                asnId,
                new AsnUnitSearchCriteria(null, null),
                Pageable.unpaged()
        );

        assertThat(page.getContent()).isEmpty();
        ArgumentCaptor<List<Order>> ordersCaptor = ArgumentCaptor.forClass(List.class);
        verify(query).orderBy(ordersCaptor.capture());
        assertThat(ordersCaptor.getValue()).hasSize(2);
        verify(typedQuery, never()).setFirstResult(any(Integer.class));
        verify(typedQuery, never()).setMaxResults(any(Integer.class));
    }
}
