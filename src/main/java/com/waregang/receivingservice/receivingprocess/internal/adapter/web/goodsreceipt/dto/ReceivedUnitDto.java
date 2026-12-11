package com.waregang.receivingservice.receivingprocess.internal.adapter.web.goodsreceipt.dto;

import com.waregang.receivingservice.receivingprocess.internal.query.goodsreceipt.projection.ReceivedUnitDetailsProjection;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

// Unit type is intentionally omitted because received_handling_units does not currently track unit types.
public record ReceivedUnitDto(
        UUID id,
        String lpn,
        @Nullable String parentLpn
) {
    public static ReceivedUnitDto from(ReceivedUnitDetailsProjection projection) {
        return new ReceivedUnitDto(
                projection.id(),
                projection.lpn(),
                projection.parentLpn()
        );
    }
}
