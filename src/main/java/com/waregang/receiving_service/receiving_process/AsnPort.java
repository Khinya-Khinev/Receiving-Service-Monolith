package com.waregang.receiving_service.receiving_process;

import com.waregang.receiving_service.common.SkuQuantityDto;

import java.util.List;
import java.util.UUID;

//TODO: split in two i for discrepancies module and receiving
public interface AsnPort {
    // receiving
    AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId);
    AsnInfo getAsnInfoById(UUID asnId);
    void closeAsn(UUID asnId);
    void validateScannedHuAgainstAsn(String scannedLpn, UUID asnId);
    void validateScannedContentAgainstAsn(String scannedSku, UUID asnId);
    // discrepancies
    List<SkuQuantityDto> findExpectedSkuQuantities(UUID asnId);
}
