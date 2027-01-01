package com.waregang.receivingservice.advancedshippingnotice.infrastructure.specifications;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.AdvancedShippingNoticeSpecification;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdvancedShippingNoticeSpecificationTest {

    @Mock
    private Root<AdvancedShippingNoticeJpa> root;

    @Mock
    private CriteriaQuery<?> query;

    @Mock
    private CriteriaBuilder criteriaBuilder;

    @Mock
    private Predicate predicate;

    @Test
    @SuppressWarnings("unchecked")
    void expectedArrivalAfter_nullAndNonNull_buildsExpectedPredicate() {
        when(criteriaBuilder.conjunction()).thenReturn(predicate);
        assertThat(AdvancedShippingNoticeSpecification.expectedArrivalAfter(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Path<Object> timelinePath = mock(Path.class);
        Path<Instant> expectedPath = mock(Path.class);
        when(root.get("arrivalTimeline")).thenReturn(timelinePath);
        when(timelinePath.<Instant>get("expected")).thenReturn(expectedPath);
        when(criteriaBuilder.greaterThanOrEqualTo(expectedPath, from)).thenReturn(predicate);

        Predicate result = AdvancedShippingNoticeSpecification.expectedArrivalAfter(from)
                .toPredicate(root, query, criteriaBuilder);

        assertThat(result).isSameAs(predicate);
        verify(criteriaBuilder).greaterThanOrEqualTo(expectedPath, from);
    }

    @Test
    @SuppressWarnings("unchecked")
    void expectedArrivalBefore_nullAndNonNull_buildsExpectedPredicate() {
        when(criteriaBuilder.conjunction()).thenReturn(predicate);
        assertThat(AdvancedShippingNoticeSpecification.expectedArrivalBefore(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        Path<Object> timelinePath = mock(Path.class);
        Path<Instant> expectedPath = mock(Path.class);
        when(root.get("arrivalTimeline")).thenReturn(timelinePath);
        when(timelinePath.<Instant>get("expected")).thenReturn(expectedPath);
        when(criteriaBuilder.lessThanOrEqualTo(expectedPath, to)).thenReturn(predicate);

        Predicate result = AdvancedShippingNoticeSpecification.expectedArrivalBefore(to)
                .toPredicate(root, query, criteriaBuilder);

        assertThat(result).isSameAs(predicate);
        verify(criteriaBuilder).lessThanOrEqualTo(expectedPath, to);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasStatus_nullAndNonNull_buildsExpectedPredicate() {
        when(criteriaBuilder.conjunction()).thenReturn(predicate);
        assertThat(AdvancedShippingNoticeSpecification.hasStatus(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Path<Object> statusPath = mock(Path.class);
        when(root.get("status")).thenReturn(statusPath);
        when(criteriaBuilder.equal(statusPath, AdvancedShippingNoticeStatus.ARRIVED)).thenReturn(predicate);

        Predicate result = AdvancedShippingNoticeSpecification.hasStatus(AdvancedShippingNoticeStatus.ARRIVED)
                .toPredicate(root, query, criteriaBuilder);

        assertThat(result).isSameAs(predicate);
        verify(criteriaBuilder).equal(statusPath, AdvancedShippingNoticeStatus.ARRIVED);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasVendorName_nullBlankAndValid_buildsLikePredicateOnlyWhenPresent() {
        when(criteriaBuilder.conjunction()).thenReturn(predicate);
        assertThat(AdvancedShippingNoticeSpecification.hasVendorName(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);
        assertThat(AdvancedShippingNoticeSpecification.hasVendorName("   ")
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Path<String> vendorPath = mock(Path.class);
        Expression<String> loweredPath = mock(Expression.class);
        when(root.<String>get("vendorName")).thenReturn(vendorPath);
        when(criteriaBuilder.lower(vendorPath)).thenReturn(loweredPath);
        when(criteriaBuilder.like(loweredPath, "%acme\\%%", LikePatternUtils.ESCAPE_CHAR)).thenReturn(predicate);

        Predicate result = AdvancedShippingNoticeSpecification.hasVendorName("Acme%")
                .toPredicate(root, query, criteriaBuilder);

        assertThat(result).isSameAs(predicate);
        verify(criteriaBuilder).like(loweredPath, "%acme\\%%", LikePatternUtils.ESCAPE_CHAR);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasWarehouseId_nullBlankAndValid_failsClosedWhenBlankAndMatchesWhenPresent() {
        when(criteriaBuilder.disjunction()).thenReturn(predicate);
        assertThat(AdvancedShippingNoticeSpecification.hasWarehouseId(null)
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);
        assertThat(AdvancedShippingNoticeSpecification.hasWarehouseId("   ")
                .toPredicate(root, query, criteriaBuilder)).isSameAs(predicate);

        Path<Object> warehousePath = mock(Path.class);
        when(root.get("warehouseId")).thenReturn(warehousePath);
        when(criteriaBuilder.equal(warehousePath, "WH-001")).thenReturn(predicate);

        Predicate result = AdvancedShippingNoticeSpecification.hasWarehouseId("WH-001")
                .toPredicate(root, query, criteriaBuilder);

        assertThat(result).isSameAs(predicate);
        verify(criteriaBuilder).equal(warehousePath, "WH-001");
    }
}
