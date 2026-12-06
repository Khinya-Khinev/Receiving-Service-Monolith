package com.waregang.receiving_service.receivingprocess;

import com.waregang.receiving_service.receivingprocess.dto.AsnInfo;

import java.util.UUID;

public interface AsnReceivingPort {
    AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId);
    AsnInfo getAsnInfoById(UUID asnId);
    void closeAsn(UUID asnId);
    void validateLpnAgainstAsn(String scannedLpn, UUID asnId);
    void validateSkuAgainstAsn(String scannedSku, UUID asnId);
}
