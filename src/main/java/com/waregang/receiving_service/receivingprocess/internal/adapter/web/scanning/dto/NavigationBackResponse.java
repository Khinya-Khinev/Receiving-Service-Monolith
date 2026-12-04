package com.waregang.receiving_service.receivingprocess.internal.adapter.web.scanning.dto;

import org.jspecify.annotations.Nullable;

public record NavigationBackResponse(
        @Nullable String currentUnitPath
) {}
