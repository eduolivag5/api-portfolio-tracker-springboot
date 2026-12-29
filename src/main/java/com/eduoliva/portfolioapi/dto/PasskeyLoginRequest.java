package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

public record PasskeyLoginRequest(
        @Schema(description = "flowToken que devolvio POST /api/auth/login") @NotBlank String flowToken,
        @Schema(description = "Respuesta de navigator.credentials.get en formato JSON de WebAuthn") @NotNull JsonNode credential,
        @Schema(description = "Opcional, solo en el login: recordar este navegador (despues bastara la passkey en el)") @Valid TrustDeviceRequest device) {
}
