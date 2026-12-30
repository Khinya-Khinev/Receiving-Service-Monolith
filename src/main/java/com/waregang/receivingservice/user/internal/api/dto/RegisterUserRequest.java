package com.waregang.receivingservice.user.internal.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
        @NotBlank
        @Size(max = 255)
        String nickname,

        @NotBlank
        @Size(max = 255)
        String warehouseId,

        @Email
        @NotBlank
        @Size(max = 254)
        String email,

        @NotBlank
        @Size(min = 8, max = 72)
        String password
) {}
