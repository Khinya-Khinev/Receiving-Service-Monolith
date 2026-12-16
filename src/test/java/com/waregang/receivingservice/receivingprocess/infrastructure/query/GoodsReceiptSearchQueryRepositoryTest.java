package com.waregang.receivingservice.receivingprocess.infrastructure.query;

import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.model.ReceivingMode;
import com.waregang.receivingservice.common.utils.CursorCodec;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.GoodsReceiptSearchQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.criteria.GoodsReceiptSearchCriteria;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.GoodsReceiptSummaryProjection;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CompoundSelection;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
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
class GoodsReceiptSearchQueryRepositoryTest {

    @Mock private EntityManager entityManager;

    @InjectMocks private GoodsReceiptSearchQueryRepository repository;

    @Test
    @SuppressWarnings("unchecked")
    void searchSummaries_pagedSortedWithFilters_appliesCriteriaProjectionTieBreakerAndCountQuery() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<GoodsReceiptSummaryProjection> query = mock(CriteriaQuery.class);
        CriteriaQuery<Long> countQuery = mock(CriteriaQuery.class);
        Root<GoodsReceiptJpa> root = mock(Root.class);
        Root<GoodsReceiptJpa> countRoot = mock(Root.class);
        TypedQuery<GoodsReceiptSummaryProjection> typedQuery = mock(TypedQuery.class);
        TypedQuery<Long> countTypedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        CompoundSelection<GoodsReceiptSummaryProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Expression<Long> countExpression = mock(Expression.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(GoodsReceiptSummaryProjection.class)).thenReturn(query);
        when(cb.createQuery(Long.class)).thenReturn(countQuery);
        when(query.from(GoodsReceiptJpa.class)).thenReturn(root);
        when(countQuery.from(GoodsReceiptJpa.class)).thenReturn(countRoot);

        doReturn(GoodsReceiptJpa.class).when(root).getJavaType();
        EntityType<GoodsReceiptJpa> entityType = mock(EntityType.class);
        SingularAttribute<GoodsReceiptJpa, String> gateAttr = mock(SingularAttribute.class);
        SingularAttribute<GoodsReceiptJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(gateAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(gateAttr).when(entityType).getAttribute("gateNumber");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(countRoot.get(anyString())).thenReturn(path);
        when(cb.construct(
                eq(GoodsReceiptSummaryProjection.class),
                any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(selection);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);
        when(cb.equal(any(), eq(GoodsReceiptStatus.OPEN))).thenReturn(predicate);
        when(cb.equal(any(), eq("WH-001"))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(cb.count(countRoot)).thenReturn(countExpression);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(entityManager.createQuery(countQuery)).thenReturn(countTypedQuery);

        GoodsReceiptSummaryProjection projection = new GoodsReceiptSummaryProjection(
                UUID.randomUUID(),
                GoodsReceiptStatus.OPEN,
                "WH-001",
                "GATE-1",
                UUID.randomUUID(),
                ReceivingMode.ASN_MATCHING,
                UUID.randomUUID()
        );
        when(typedQuery.getResultList()).thenReturn(List.of(projection));
        when(countTypedQuery.getSingleResult()).thenReturn(5L);

        Pageable pageable = PageRequest.of(1, 1, Sort.by("gateNumber").ascending());
        GoodsReceiptSearchCriteria criteria = new GoodsReceiptSearchCriteria("WH-001", GoodsReceiptStatus.OPEN);

        Page<GoodsReceiptSummaryProjection> page = repository.searchSummaries(criteria, pageable);

        assertThat(page.getContent()).containsExactly(projection);
        assertThat(page.getTotalElements()).isEqualTo(5L);
        assertThat(page.getPageable().getSort()).containsExactly(
                Sort.Order.asc("gateNumber"),
                Sort.Order.asc("id")
        );
        ArgumentCaptor<List<Order>> ordersCaptor = ArgumentCaptor.forClass(List.class);
        verify(query).orderBy(ordersCaptor.capture());
        assertThat(ordersCaptor.getValue()).hasSize(2);
        verify(typedQuery).setFirstResult(1);
        verify(typedQuery).setMaxResults(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchSummaries_unsorted_appliesDefaultIdDescOrdering() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<GoodsReceiptSummaryProjection> query = mock(CriteriaQuery.class);
        Root<GoodsReceiptJpa> root = mock(Root.class);
        TypedQuery<GoodsReceiptSummaryProjection> typedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        CompoundSelection<GoodsReceiptSummaryProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(GoodsReceiptSummaryProjection.class)).thenReturn(query);
        when(query.from(GoodsReceiptJpa.class)).thenReturn(root);

        doReturn(GoodsReceiptJpa.class).when(root).getJavaType();
        EntityType<GoodsReceiptJpa> entityType = mock(EntityType.class);
        SingularAttribute<GoodsReceiptJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(cb.construct(
                eq(GoodsReceiptSummaryProjection.class),
                any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(selection);
        when(cb.conjunction()).thenReturn(predicate);
        when(cb.and(any(Predicate.class), any(Predicate.class))).thenReturn(predicate);
        when(cb.desc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());

        Page<GoodsReceiptSummaryProjection> page = repository.searchSummaries(
                new GoodsReceiptSearchCriteria(null, null),
                Pageable.unpaged()
        );

        assertThat(page.getPageable().getSort()).containsExactly(Sort.Order.desc("id"));
        verify(query).orderBy(any(List.class));
        verify(typedQuery, never()).setFirstResult(any(Integer.class));
        verify(typedQuery, never()).setMaxResults(any(Integer.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchSummariesCursor_withValidCursorAndDefaultIdDesc_appliesSingleKeysetPredicate() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<GoodsReceiptSummaryProjection> query = mock(CriteriaQuery.class);
        Root<GoodsReceiptJpa> root = mock(Root.class);
        TypedQuery<GoodsReceiptSummaryProjection> typedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        CompoundSelection<GoodsReceiptSummaryProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(GoodsReceiptSummaryProjection.class)).thenReturn(query);
        when(query.from(GoodsReceiptJpa.class)).thenReturn(root);

        doReturn(GoodsReceiptJpa.class).when(root).getJavaType();
        EntityType<GoodsReceiptJpa> entityType = mock(EntityType.class);
        SingularAttribute<GoodsReceiptJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(cb.construct(
                eq(GoodsReceiptSummaryProjection.class),
                any(), any(), any(), any(), any(), any(), any()
        )).thenReturn(selection);
        when(cb.and(any(Predicate[].class))).thenReturn(predicate);
        when(cb.equal(any(), eq("WH-001"))).thenReturn(predicate);
        when(cb.lessThan(any(), any(UUID.class))).thenReturn(predicate);
        when(cb.desc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(2)).thenReturn(typedQuery);

        UUID cursorId = UUID.fromString("01948000-0000-7000-8000-000000000009");
        UUID rowId = UUID.fromString("01948000-0000-7000-8000-000000000008");
        GoodsReceiptSummaryProjection projection = new GoodsReceiptSummaryProjection(
                rowId, GoodsReceiptStatus.OPEN, "WH-001", "GATE-1", UUID.randomUUID(), ReceivingMode.ASN_MATCHING, UUID.randomUUID()
        );
        when(typedQuery.getResultList()).thenReturn(List.of(projection));

        Sort idDesc = Sort.by(Sort.Order.desc("id"));
        String hash = CursorCodec.filterHash("goods-receipt-search", "WH-001", null);
        String cursor = CursorCodec.encode(idDesc, hash, List.of(cursorId), cursorId);

        CursorPageResponse<GoodsReceiptSummaryProjection> response = repository.searchSummariesCursor(
                new GoodsReceiptSearchCriteria("WH-001", null),
                Sort.unsorted(),
                1,
                cursor
        );

        assertThat(response.content()).containsExactly(projection);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
        verify(cb).lessThan(any(), eq(cursorId));
        verify(query).where(predicate);
    }
}
