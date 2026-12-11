package com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

// Unit type is not returned because received_handling_units does not currently store a type.
public record ReceivedUnitDetailsProjection(
        UUID id,
        String lpn,
        @Nullable String parentLpn
) {
}
