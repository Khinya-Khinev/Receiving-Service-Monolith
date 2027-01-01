package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.HandlingUnitType;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Root;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;
import org.springframework.data.jpa.domain.Specification;

import java.util.UUID;

@UtilityClass
public class HandlingUnitSpecification {

    public static Specification<HandlingUnitJpa> hasAsnId(UUID asnId) {
        return (root, _, cb) -> cb.equal(root.get("asn").get("id"), asnId);
    }

    public static Specification<HandlingUnitJpa> hasType(@Nullable HandlingUnitType type) {
        return (root, _, cb) -> {
            if (type == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("type"), type);
        };
    }

    public static Specification<HandlingUnitJpa> hasParentLpn(@Nullable String parentLpn) {
        return (root, _, cb) -> {
            if (parentLpn == null || parentLpn.isBlank()) {
                return cb.conjunction();
            }
            return cb.like(
                    cb.lower(getOrJoinParent(root).get("lpn")),
                    LikePatternUtils.toLowerContainsPattern(parentLpn),
                    LikePatternUtils.ESCAPE_CHAR
            );
        };
    }

    @SuppressWarnings("unchecked")
    private static Join<HandlingUnitJpa, HandlingUnitJpa> getOrJoinParent(Root<HandlingUnitJpa> root) {
        return (Join<HandlingUnitJpa, HandlingUnitJpa>) root.getJoins().stream()
                .filter(j -> "parentUnit".equals(j.getAttribute().getName()) && j.getJoinType() == JoinType.LEFT)
                .findFirst()
                .orElseGet(() -> root.join("parentUnit", JoinType.LEFT));
    }
}
