package com.waregang.receiving_service.discrepanciesreport.internal.adapter;

import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.discrepanciesreport.internal.application.ReceiptDiscrepancyPort;
import com.waregang.receiving_service.receivingprocess.ReceivingProcessQueryApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ReceiptDiscrepancyAdapter implements ReceiptDiscrepancyPort {

    private final ReceivingProcessQueryApi receivingProcessQueryApi;

    @Override
    public List<SkuQuantityDto> findActualSkuQuantitiesByReceiptId(UUID receiptId) {
        return receivingProcessQueryApi.findActualSkuQuantitiesByReceiptId(receiptId);
    }
}
