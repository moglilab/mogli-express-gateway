package com.moglix.gateway.auth.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

public record GatewayMicrosoftLoginRequest(
        @NotBlank(message = "Microsoft token is required")
        @JsonAlias({"idToken", "microsoftToken", "accessToken"})
        String token
) {
}
