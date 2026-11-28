package com.waregang.receiving_service.discrepancies;

import com.waregang.receiving_service.common.SkuQuantityDto;

import java.util.List;
import java.util.UUID;

public interface AsnDiscrepancyPort {
    List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId);
}
