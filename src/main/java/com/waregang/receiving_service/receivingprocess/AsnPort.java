package com.waregang.receiving_service.receivingprocess;

import java.util.UUID;

public interface AsnPort {
    AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId);
    AsnInfo getAsnInfoById(UUID asnId);
    void closeAsn(UUID asnId);
    void validateScannedHuAgainstAsn(String scannedLpn, UUID asnId);
    void validateScannedContentAgainstAsn(String scannedSku, UUID asnId);
}
