package com.waregang.receiving_service.receivingprocess.internal.query.scanning.projection;

import java.util.UUID;

public record ReceivedContentNodeProjection(
        UUID containerUnitId,
        String containerLpn,
        String sku,
        Long quantity
) {
}
