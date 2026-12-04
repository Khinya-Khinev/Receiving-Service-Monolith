package com.waregang.receiving_service.receivingprocess.internal.query.goodsreceipt.projection;

import org.jspecify.annotations.Nullable;

public record ReceivedUnitDetailsProjection(
        String unitType,
        String lpn,
        @Nullable String parentLpn
) {
}
