package com.waregang.receiving_service.receiving_process.internal.application.ports;

import com.waregang.receiving_service.common.internal.SkuQuantityDto;
import com.waregang.receiving_service.receiving_process.internal.domain.model.ReceivedContent;

import java.util.List;
import java.util.UUID;

public interface ReceivedContentRepositoryPort {
    ReceivedContent save(ReceivedContent content);
    List<ReceivedContent> findAll();
    List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId);

}