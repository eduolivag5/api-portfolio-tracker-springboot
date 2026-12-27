package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record LoginResponse(
        @Schema(description = "JWT que hay que enviar en la cabecera Authorization: Bearer <token>") String token,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Momento en que caduca el token (UTC)") Instant expiresAt) {
}
