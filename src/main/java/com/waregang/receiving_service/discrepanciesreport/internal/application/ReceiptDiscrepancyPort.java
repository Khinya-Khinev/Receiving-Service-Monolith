package com.waregang.receiving_service.discrepanciesreport.internal.application;


import com.waregang.receiving_service.common.SkuQuantityDto;

import java.util.List;
import java.util.UUID;

public interface ReceiptDiscrepancyPort {
    List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId);
}
