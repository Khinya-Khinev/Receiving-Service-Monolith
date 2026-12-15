package com.waregang.receivingservice.discrepanciesreport;

import com.waregang.receivingservice.common.model.SkuQuantityDto;

import java.util.List;
import java.util.UUID;

public interface AsnDiscrepancyPort {
    List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId);
}
