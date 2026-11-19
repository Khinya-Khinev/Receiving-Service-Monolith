package com.waregang.receiving_service.receiving_process.internal.api.dto;

import jakarta.validation.constraints.NotBlank;

public record ScanHandlingUnitRequest(
        @NotBlank
        String lpn
) {
}
