package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.PasskeyCredential;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record PasskeyResponse(
        Long id,
        @Schema(example = "iPhone") String name,
        Instant createdAt,
        @Schema(description = "Ultima vez que se uso para iniciar sesion") Instant lastUsedAt,
        @Schema(description = "Sincronizada entre dispositivos (p. ej. por iCloud Llavero)") boolean synced) {

    public static PasskeyResponse from(PasskeyCredential c) {
        return new PasskeyResponse(c.getId(), c.getName(), c.getCreatedAt(), c.getLastUsedAt(), c.isBackupState());
    }
}
