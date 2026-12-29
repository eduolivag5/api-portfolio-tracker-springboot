package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Recordar el navegador al terminar el login con passkey: su clave publica (ECDSA P-256). */
public record TrustDeviceRequest(
        @Schema(example = "iPhone") @NotBlank @Size(max = 100) String name,
        @Schema(description = "Clave publica ECDSA P-256 en formato SubjectPublicKeyInfo (spki), en Base64") @NotBlank @Size(max = 512) String publicKey) {
}
