package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record DeviceLoginRequest(
        @Schema(description = "flowToken que devolvio POST /api/auth/login/device/options") @NotBlank String flowToken,
        @Schema(description = "Firma ECDSA P-256 / SHA-256 (r||s, 64 bytes) en Base64URL de \"portfolio-device-login:\" + challenge, "
                + "hecha con la clave privada del dispositivo") @NotBlank @Size(max = 200) String signature,
        @Schema(description = "Respuesta de navigator.credentials.get en formato JSON de WebAuthn") @NotNull JsonNode credential) {
}
