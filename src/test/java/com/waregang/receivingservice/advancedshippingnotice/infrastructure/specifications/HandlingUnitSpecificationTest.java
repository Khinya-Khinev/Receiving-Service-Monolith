package com.waregang.receivingservice.advancedshippingnotice.infrastructure.specifications;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications.HandlingUnitSpecification;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.Attribute;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HandlingUnitSpecificationTest {

    @Mock private Root<HandlingUnitJpa> root;
    @Mock private CriteriaQuery<?> query;
    @Mock private CriteriaBuilder cb;
    @Mock private Predicate predicate;

    @Test
    @SuppressWarnings("unchecked")
    void hasAsnId_validId_buildsEqualityPredicate() {
        UUID asnId = UUID.randomUUID();
        Path<Object> asnPath = mock(Path.class);
        Path<Object> idPath = mock(Path.class);
        when(root.get("asn")).thenReturn(asnPath);
        when(asnPath.get("id")).thenReturn(idPath);
        when(cb.equal(idPath, asnId)).thenReturn(predicate);

        Predicate result = HandlingUnitSpecification.hasAsnId(asnId).toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).equal(idPath, asnId);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasType_nullAndNonNull_buildsExpectedPredicate() {
        when(cb.conjunction()).thenReturn(predicate);
        assertThat(HandlingUnitSpecification.hasType(null).toPredicate(root, query, cb)).isSameAs(predicate);

        Path<Object> typePath = mock(Path.class);
        when(root.get("type")).thenReturn(typePath);
        when(cb.equal(typePath, HandlingUnitType.PALLET)).thenReturn(predicate);

        Predicate result = HandlingUnitSpecification.hasType(HandlingUnitType.PALLET).toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).equal(typePath, HandlingUnitType.PALLET);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hasParentLpn_nullBlankAndPresent_reusesExistingLeftJoinOrJoinsParentUnit() {
        when(cb.conjunction()).thenReturn(predicate);
        assertThat(HandlingUnitSpecification.hasParentLpn(null).toPredicate(root, query, cb)).isSameAs(predicate);
        assertThat(HandlingUnitSpecification.hasParentLpn("  ").toPredicate(root, query, cb)).isSameAs(predicate);

        Join<HandlingUnitJpa, Object> existingJoin = mock(Join.class);
        Attribute<HandlingUnitJpa, Object> attribute = mock(Attribute.class);
        Path<String> parentLpnPath = mock(Path.class);
        Expression<String> loweredPath = mock(Expression.class);
        when(attribute.getName()).thenReturn("parentUnit");
        doReturn(attribute).when(existingJoin).getAttribute();
        when(existingJoin.getJoinType()).thenReturn(JoinType.LEFT);
        when(root.getJoins()).thenReturn(Set.of(existingJoin));
        when(existingJoin.<String>get("lpn")).thenReturn(parentLpnPath);
        when(cb.lower(parentLpnPath)).thenReturn(loweredPath);
        when(cb.like(loweredPath, "%pallet\\_100%", LikePatternUtils.ESCAPE_CHAR)).thenReturn(predicate);

        Predicate result = HandlingUnitSpecification.hasParentLpn("PALLET_100").toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).like(loweredPath, "%pallet\\_100%", LikePatternUtils.ESCAPE_CHAR);
    }
}
