package com.waregang.receiving_service.receivingprocess.internal.infrastructure.specifications;

import com.waregang.receiving_service.receivingprocess.internal.domain.model.GoodsReceiptStatus;
import com.waregang.receiving_service.receivingprocess.internal.infrastructure.jpa_entities.GoodsReceiptJpa;
import lombok.experimental.UtilityClass;
import org.springframework.data.jpa.domain.Specification;

@UtilityClass
public class GoodsReceiptSpecification {

    public static Specification<GoodsReceiptJpa> hasStatus(GoodsReceiptStatus status) {
        return (root, query, criteriaBuilder) -> {
            if (status == null) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.equal(root.get("status"), status);
        };
    }

    public static Specification<GoodsReceiptJpa> hasWarehouseId(String warehouseId) {
        return (root, query, criteriaBuilder) -> {
            if (warehouseId == null || warehouseId.isBlank()) {
                return criteriaBuilder.conjunction();
            }
            return criteriaBuilder.equal(root.get("warehouseId"), warehouseId);
        };
    }
}
