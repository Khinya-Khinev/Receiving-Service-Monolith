<<<<<<<< HEAD:src/main/java/com/waregang/receiving_service/advanced_shipping_notice/module_port/AsnPort.java
package com.waregang.receiving_service.advanced_shipping_notice.module_port;
========
package com.waregang.receiving_service.receiving_process;
>>>>>>>> 633ed68 (ref: move AsnInfo interface to module that uses it):src/main/java/com/waregang/receiving_service/receiving_process/AsnPort.java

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
