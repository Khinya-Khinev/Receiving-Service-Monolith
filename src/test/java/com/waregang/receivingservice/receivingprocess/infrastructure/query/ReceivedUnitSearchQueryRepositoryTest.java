package com.waregang.receivingservice.receivingprocess.infrastructure.query;

import com.waregang.receivingservice.common.model.CursorPageResponse;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import com.waregang.receivingservice.receivingprocess.internal.domain.ReceivedUnitJpa;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.query.ReceivedUnitSearchQueryRepository;
import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReceivedUnitSearchQueryRepositoryTest {

    @Mock private EntityManager entityManager;

    @InjectMocks private ReceivedUnitSearchQueryRepository repository;

    @Test
    @SuppressWarnings("unchecked")
    void searchUnitsCursor_withoutParentFilter_usesLeftJoinAndLimitPlusOne() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<ReceivedUnitDetailsProjection> query = mock(CriteriaQuery.class);
        Root<ReceivedUnitJpa> root = mock(Root.class);
        Join<ReceivedUnitJpa, ReceivedUnitJpa> parentJoin = mock(Join.class);
        TypedQuery<ReceivedUnitDetailsProjection> typedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        Path<Object> parentLpnPath = mock(Path.class);
        CompoundSelection<ReceivedUnitDetailsProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(ReceivedUnitDetailsProjection.class)).thenReturn(query);
        when(query.from(ReceivedUnitJpa.class)).thenReturn(root);
        doReturn(parentJoin).when(root).join("parentUnit", JoinType.LEFT);

        doReturn(ReceivedUnitJpa.class).when(root).getJavaType();
        EntityType<ReceivedUnitJpa> entityType = mock(EntityType.class);
        SingularAttribute<ReceivedUnitJpa, String> lpnAttr = mock(SingularAttribute.class);
        SingularAttribute<ReceivedUnitJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(lpnAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(lpnAttr).when(entityType).getAttribute("lpn");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        when(parentJoin.get("lpn")).thenReturn(parentLpnPath);
        when(cb.construct(eq(ReceivedUnitDetailsProjection.class), any(), any(), any())).thenReturn(selection);
        UUID receiptId = UUID.randomUUID();
        when(cb.equal(any(), eq(receiptId))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(2)).thenReturn(typedQuery);

        ReceivedUnitDetailsProjection p1 = new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-1", null);
        ReceivedUnitDetailsProjection p2 = new ReceivedUnitDetailsProjection(UUID.randomUUID(), "LPN-2", null);
        when(typedQuery.getResultList()).thenReturn(List.of(p1, p2));

        CursorPageResponse<ReceivedUnitDetailsProjection> result =
                repository.searchUnitsCursor(receiptId, null, Sort.unsorted(), 1, null);

        assertThat(result.content()).containsExactly(p1);
        assertThat(result.hasNext()).isTrue();
        assertThat(result.nextCursor()).isNotBlank();
        verify(root).join("parentUnit", JoinType.LEFT);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchUnitsCursor_withParentLpn_usesInnerJoinWithContainsLike() {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<ReceivedUnitDetailsProjection> query = mock(CriteriaQuery.class);
        Root<ReceivedUnitJpa> root = mock(Root.class);
        Join<ReceivedUnitJpa, ReceivedUnitJpa> parentJoin = mock(Join.class);
        TypedQuery<ReceivedUnitDetailsProjection> typedQuery = mock(TypedQuery.class);
        Path<Object> path = mock(Path.class);
        Path<String> parentLpnPath = mock(Path.class);
        Expression<String> lowerExpr = mock(Expression.class);
        CompoundSelection<ReceivedUnitDetailsProjection> selection = mock(CompoundSelection.class);
        Order order = mock(Order.class);
        Predicate predicate = mock(Predicate.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(ReceivedUnitDetailsProjection.class)).thenReturn(query);
        when(query.from(ReceivedUnitJpa.class)).thenReturn(root);
        doReturn(parentJoin).when(root).join("parentUnit", JoinType.INNER);

        doReturn(ReceivedUnitJpa.class).when(root).getJavaType();
        EntityType<ReceivedUnitJpa> entityType = mock(EntityType.class);
        SingularAttribute<ReceivedUnitJpa, String> lpnAttr = mock(SingularAttribute.class);
        SingularAttribute<ReceivedUnitJpa, UUID> idAttr = mock(SingularAttribute.class);
        when(lpnAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        when(idAttr.getPersistentAttributeType()).thenReturn(Attribute.PersistentAttributeType.BASIC);
        doReturn(entityType).when(root).getModel();
        doReturn(lpnAttr).when(entityType).getAttribute("lpn");
        doReturn(idAttr).when(entityType).getAttribute("id");
        when(root.get(anyString())).thenReturn(path);
        doReturn(parentLpnPath).when(parentJoin).get("lpn");
        when(cb.construct(eq(ReceivedUnitDetailsProjection.class), any(), any(), any())).thenReturn(selection);
        UUID receiptId = UUID.randomUUID();
        when(cb.equal(any(), eq(receiptId))).thenReturn(predicate);
        when(cb.lower(parentLpnPath)).thenReturn(lowerExpr);
        when(cb.like(lowerExpr, "%pal\\_1%", LikePatternUtils.ESCAPE_CHAR)).thenReturn(predicate);
        when(cb.and(any(Predicate[].class))).thenReturn(predicate);
        when(cb.asc(any(Expression.class), eq(Nulls.NONE))).thenReturn(order);
        when(entityManager.createQuery(query)).thenReturn(typedQuery);
        when(typedQuery.setMaxResults(11)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());

        CursorPageResponse<ReceivedUnitDetailsProjection> result =
                repository.searchUnitsCursor(receiptId, "PAL_1", Sort.unsorted(), 10, null);

        assertThat(result.content()).isEmpty();
        verify(root).join("parentUnit", JoinType.INNER);
        verify(cb).like(lowerExpr, "%pal\\_1%", LikePatternUtils.ESCAPE_CHAR);
    }
}
