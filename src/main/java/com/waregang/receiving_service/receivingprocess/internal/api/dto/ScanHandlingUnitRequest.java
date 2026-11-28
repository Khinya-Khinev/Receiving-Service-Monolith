package com.waregang.receiving_service.receivingprocess.internal.api.dto;

import jakarta.validation.constraints.NotBlank;

public record ScanHandlingUnitRequest(
        @NotBlank
        String lpn
) {
}
