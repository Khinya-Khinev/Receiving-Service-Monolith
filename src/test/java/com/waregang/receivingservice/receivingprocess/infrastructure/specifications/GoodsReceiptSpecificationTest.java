package com.waregang.receivingservice.receivingprocess.infrastructure.specifications;

import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptJpa;
import com.waregang.receivingservice.receivingprocess.internal.domain.GoodsReceiptStatus;
import com.waregang.receivingservice.receivingprocess.internal.infrastructure.specifications.GoodsReceiptSpecification;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoodsReceiptSpecificationTest {

    @Mock
    private Root<GoodsReceiptJpa> root;

    @Mock
    private CriteriaQuery<?> query;

    @Mock
    private CriteriaBuilder criteriaBuilder;

    @Mock
    private Predicate predicate;

    @Test
    @SuppressWarnings("unchecked")
    void hasStatus_nullAndNonNull_buildsExpectedPredicate() {
        when(criteriaBuilder.conjunction()).thenReturn(predicate);
        assertThat(GoodsReceiptSpecification.hasStatus(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Path<Object> statusPath = mock(Path.class);
        Predicate statusPredicate = mock(Predicate.class);
        when(root.get("status")).thenReturn(statusPath);
        when(criteriaBuilder.equal(statusPath, GoodsReceiptStatus.OPEN)).thenReturn(statusPredicate);

        assertThat(GoodsReceiptSpecification.hasStatus(GoodsReceiptStatus.OPEN)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(statusPredicate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasWarehouseId_nullBlankAndValid_failsClosedWhenBlankAndMatchesWhenPresent() {
        when(criteriaBuilder.disjunction()).thenReturn(predicate);
        assertThat(GoodsReceiptSpecification.hasWarehouseId(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);
        assertThat(GoodsReceiptSpecification.hasWarehouseId("   ")
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Path<Object> warehousePath = mock(Path.class);
        Predicate warehousePredicate = mock(Predicate.class);
        when(root.get("warehouseId")).thenReturn(warehousePath);
        when(criteriaBuilder.equal(warehousePath, "WH-001")).thenReturn(warehousePredicate);

        assertThat(GoodsReceiptSpecification.hasWarehouseId("WH-001")
                .toPredicate(root, query, criteriaBuilder)).isSameAs(warehousePredicate);
    }
}
