package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Dispositivo recien recordado: el navegador guarda {@code deviceId} junto a su clave privada. */
public record TrustedDeviceGrant(
        @Schema(description = "Identificador para POST /api/auth/login/device/options") String deviceId,
        @Schema(description = "Hasta cuando es de confianza; despues vuelve a pedir la clave") Instant expiresAt) {
}
