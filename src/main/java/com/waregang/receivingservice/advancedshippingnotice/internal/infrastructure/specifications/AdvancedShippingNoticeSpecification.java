package com.waregang.receivingservice.advancedshippingnotice.internal.infrastructure.specifications;

import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeJpa;
import com.waregang.receivingservice.advancedshippingnotice.internal.domain.AdvancedShippingNoticeStatus;
import com.waregang.receivingservice.common.utils.LikePatternUtils;
import lombok.experimental.UtilityClass;
import org.springframework.data.jpa.domain.Specification;
import java.time.Instant;

@UtilityClass
public class AdvancedShippingNoticeSpecification {

    public static Specification<AdvancedShippingNoticeJpa> expectedArrivalAfter(Instant fromDate) {
        return (root, _, criteriaBuilder) -> {
            if (fromDate == null) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.greaterThanOrEqualTo(root.get("arrivalTimeline").get("expected"), fromDate);
        };
    }

    public static Specification<AdvancedShippingNoticeJpa> expectedArrivalBefore(Instant toDate) {
        return (root, _, criteriaBuilder) -> {
            if (toDate == null) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.lessThanOrEqualTo(root.get("arrivalTimeline").get("expected"), toDate);
        };
    }

    public static Specification<AdvancedShippingNoticeJpa> hasStatus(AdvancedShippingNoticeStatus status) {
        return (root, _, criteriaBuilder) -> {
            if (status == null) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.equal(root.get("status"), status);
        };
    }

    public static Specification<AdvancedShippingNoticeJpa> hasVendorName(String vendorName) {
        return (root, _, criteriaBuilder) -> {
            if (vendorName == null || vendorName.isBlank()) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.like(
                    criteriaBuilder.lower(root.get("vendorName")),
                    LikePatternUtils.toLowerContainsPattern(vendorName),
                    LikePatternUtils.ESCAPE_CHAR
            );
        };
    }

    public static Specification<AdvancedShippingNoticeJpa> hasWarehouseId(String warehouseId) {
        return (root, _, criteriaBuilder) -> {
            if (warehouseId == null || warehouseId.isBlank()) {
                return criteriaBuilder.disjunction();
            }
            return criteriaBuilder.equal(root.get("warehouseId"), warehouseId);
        };
    }
}
