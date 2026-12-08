package com.moglix.gateway.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record GatewayRefreshRequest(
        @NotNull(message = "Project code is required")
        ProjectCode project,

        @NotBlank(message = "Refresh token is required")
        String refreshToken
) {
}
