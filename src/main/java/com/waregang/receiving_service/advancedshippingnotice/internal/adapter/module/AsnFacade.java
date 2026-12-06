package com.waregang.receiving_service.advancedshippingnotice.internal.adapter.module;

import com.waregang.receiving_service.advancedshippingnotice.internal.command.AsnCommandService;
import com.waregang.receiving_service.advancedshippingnotice.internal.query.AsnQueryService;
import com.waregang.receiving_service.common.SkuQuantityDto;
import com.waregang.receiving_service.discrepanciesreport.AsnDiscrepancyPort;
import com.waregang.receiving_service.receivingprocess.dto.AsnInfo;
import com.waregang.receiving_service.receivingprocess.AsnReceivingPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Component
public class AsnFacade implements AsnReceivingPort, AsnDiscrepancyPort {

    private final AsnCommandService commandService;
    private final AsnQueryService queryService;

    @Override
    public AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId) {
        return commandService.markAsArrived(asnNumber, managerWarehouseId);
    }

    @Override
    public AsnInfo getAsnInfoById(UUID asnId) {
        return queryService.getAsnInfoById(asnId);
    }

    @Override
    public void closeAsn(UUID asnId) {
        commandService.closeAsn(asnId);
    }

    @Override
    public void validateLpnAgainstAsn(String scannedLpn, UUID asnId) {
        queryService.validateLpnAgainstAsn(scannedLpn, asnId);
    }

    @Override
    public void validateSkuAgainstAsn(String scannedSku, UUID asnId) {
        queryService.validateSkuAgainstAsn(scannedSku, asnId);
    }

    @Override
    public List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId) {
        return queryService.findExpectedSkuQuantities(asnId);
    }
}
