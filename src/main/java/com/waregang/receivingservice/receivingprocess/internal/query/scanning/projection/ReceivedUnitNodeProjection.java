package com.waregang.receivingservice.receivingprocess.internal.query.scanning.projection;

import org.jspecify.annotations.Nullable;

import java.util.UUID;

public record ReceivedUnitNodeProjection(
        UUID id,
        String lpn,
        @Nullable UUID parentUnitId
) {
}
