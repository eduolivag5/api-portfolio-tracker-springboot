package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record PasskeyRegistrationRequest(
        @Schema(description = "flowToken que devolvio POST /api/auth/passkeys/registration-options") @NotBlank String flowToken,
        @Schema(example = "iPhone") @NotBlank @Size(max = 100) String name,
        @Schema(description = "Respuesta de navigator.credentials.create en formato JSON de WebAuthn") @NotNull JsonNode credential) {
}
