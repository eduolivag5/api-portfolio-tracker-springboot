package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.TrustedDevice;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record TrustedDeviceResponse(
        Long id,
        @Schema(description = "Identificador publico; el navegador lo compara con el suyo para marcar \"este dispositivo\"") String deviceId,
        @Schema(example = "iPhone") String name,
        Instant createdAt,
        Instant expiresAt,
        @Schema(description = "Ultima vez que se uso para entrar") Instant lastUsedAt) {

    public static TrustedDeviceResponse from(TrustedDevice d) {
        return new TrustedDeviceResponse(d.getId(), d.getDeviceId(), d.getName(), d.getCreatedAt(), d.getExpiresAt(), d.getLastUsedAt());
    }
}
