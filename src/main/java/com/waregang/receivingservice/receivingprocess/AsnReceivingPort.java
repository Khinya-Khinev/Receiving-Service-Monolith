package com.waregang.receivingservice.receivingprocess;

import com.waregang.receivingservice.receivingprocess.dto.AsnInfo;

import java.util.UUID;

public interface AsnReceivingPort {
    AsnInfo findAndMarkAsArrived(String asnNumber, String managerWarehouseId);
    AsnInfo getAsnInfoById(UUID asnId);
    void closeAsn(UUID asnId);
    void validateLpnAgainstAsn(String scannedLpn, UUID asnId);
    void validateSkuAgainstAsn(String scannedSku, UUID asnId);
}
