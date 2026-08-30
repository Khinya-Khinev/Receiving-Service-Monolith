package com.waregang.receiving_service.receivingprocess.internal.api.dto;

import org.jspecify.annotations.Nullable;

public record NavigationBackResponse(
        @Nullable String currentUnitPath
) {
}
