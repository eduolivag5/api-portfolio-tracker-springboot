package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Primer paso del login: solo la clave (la web tiene un unico usuario). */
public record LoginRequest(
        @Schema(example = "una-clave-larga-y-unica") @NotBlank @Size(max = 128) String password) {

    @Override
    public String toString() {
        return "LoginRequest[password=***]";
    }
}
