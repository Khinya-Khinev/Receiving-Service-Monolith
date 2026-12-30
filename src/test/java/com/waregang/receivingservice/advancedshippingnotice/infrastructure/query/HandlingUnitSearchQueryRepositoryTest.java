package com.waregang.receivingservice.advancedshippingnotice.infrastructure.query;

import com.khinya.exceptionhandling.application.AppException;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.query.HandlingUnitSearchQueryRepository;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.projection.AsnUnitProjection;
import com.waregang.receivingservice.advancedshippingnotice.internal.query.serachcriteria.AsnUnitSearchCriteria;
import com.waregang.receivingservice.common.ValidationErrorCode;
import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.common.utils.PaginationUtils;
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
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HandlingUnitSearchQueryRepositoryTest {

    @Mock private EntityManager entityManager;

    @InjectMocks private HandlingUnitSearchQueryRepository repository;

    @Test
    @SuppressWarnings("unchecked")
    void searchUnitsCursor_sortedFirstPageWithOverflow_returnsLimitAndEncodesCursor() {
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
        SingularAttribute<HandlingUnitJpa, String> typeAttr = mock(SingularAttribute.class);
        SingularAttribute<HandlingUnitJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(typeAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(typeAttr).when(entityType).getAttribute("type");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(path.get(anyString())).thenReturn(childPath);
        when(parentJoin.get(anyString())).thenReturn(childPath);

        UUID asnId = UUID.randomUUID();
        when(cb.construct(eq(AsnUnitProjection.class), any(), any(), any(), any())).thenReturn(selection);
        when(cb.conjunction()).thenReturn(predicate);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);
        when(cb.equal(any(), eq(asnId))).thenReturn(predicate);
        when(cb.equal(any(), eq(HandlingUnitType.PALLET))).thenReturn(predicate);
        when(cb.desc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(2)).thenReturn(typedQuery);

        UUID unit1Id = UUID.fromString("01948000-0000-7000-8000-000000000001");
        UUID unit2Id = UUID.fromString("01948000-0000-7000-8000-000000000002");
        AsnUnitProjection p1 = new AsnUnitProjection(unit1Id, HandlingUnitType.PALLET, "LPN-1", null);
        AsnUnitProjection p2 = new AsnUnitProjection(unit2Id, HandlingUnitType.PALLET, "LPN-2", null);
        when(typedQuery.getResultList()).thenReturn(List.of(p1, p2));

        Sort requestedSort = Sort.by(Sort.Order.desc("type"));
        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(HandlingUnitType.PALLET, null);

        CursorPageResponse<AsnUnitProjection> response = repository.searchUnitsCursor(asnId, criteria, requestedSort, 1, null);

        assertThat(response.content()).containsExactly(p1);
        assertThat(response.hasNext()).isTrue();
        assertThat(response.nextCursor()).isNotBlank();
        assertThat(response.size()).isEqualTo(1);
        verify(typedQuery).setMaxResults(2);

        ArgumentCaptor<List<Order>> ordersCaptor = ArgumentCaptor.forClass(List.class);
        verify(query).orderBy(ordersCaptor.capture());
        assertThat(ordersCaptor.getValue()).hasSize(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchUnitsCursor_withValidCursorAndUnsorted_appliesKeysetPredicateAndDefaultSort() {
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
        UUID lastUnitId = UUID.fromString("01948000-0000-7000-8000-000000000001");
        Sort effectiveDefault = Sort.by(Sort.Order.asc("lpn"), Sort.Order.asc(PaginationUtils.ID_PROPERTY));
        String filterHash = CursorCodec.filterHash("asn-units", asnId, null, null);
        String cursor = CursorCodec.encode(effectiveDefault, filterHash, List.of("LPN-1", lastUnitId), lastUnitId);

        when(cb.construct(eq(AsnUnitProjection.class), any(), any(), any(), any())).thenReturn(selection);
        when(cb.and(any(Predicate[].class))).thenReturn(predicate);
        when(cb.equal(any(), eq(asnId))).thenReturn(predicate);
        when(cb.equal(any(), eq("LPN-1"))).thenReturn(predicate);
        when(cb.greaterThan(any(), eq("LPN-1"))).thenReturn(predicate);
        when(cb.greaterThan(any(), eq(lastUnitId))).thenReturn(predicate);
        when(cb.isNull(any())).thenReturn(predicate);
        when(cb.or(any(Expression.class), any(Expression.class))).thenReturn(predicate);
        when(cb.or(any(Predicate[].class))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(11)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());

        CursorPageResponse<AsnUnitProjection> response = repository.searchUnitsCursor(
                asnId,
                new AsnUnitSearchCriteria(null, null),
                Sort.unsorted(),
                10,
                cursor
        );

        assertThat(response.content()).isEmpty();
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
        verify(cb).or(any(Predicate[].class));
        verify(query).where(predicate);
    }

    @Test
    void searchUnitsCursor_invalidCursor_throwsInvalidCursorBeforeQuerying() {
        UUID asnId = UUID.randomUUID();
        AsnUnitSearchCriteria criteria = new AsnUnitSearchCriteria(null, null);
        Sort unsorted = Sort.unsorted();

        assertThatThrownBy(() -> repository.searchUnitsCursor(asnId, criteria, unsorted, 10, "bad-cursor"))
                .isInstanceOf(AppException.class)
                .matches(ex -> ((AppException) ex).getErrorCode() == ValidationErrorCode.INVALID_CURSOR);

        verifyNoInteractions(entityManager);
    }
}
