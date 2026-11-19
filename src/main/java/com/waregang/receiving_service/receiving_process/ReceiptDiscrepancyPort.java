package com.waregang.receiving_service.receiving_process;

import com.waregang.receiving_service.common.SkuQuantityDto;

import java.util.List;
import java.util.UUID;

public interface ReceiptDiscrepancyPort {
    List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId);
}
