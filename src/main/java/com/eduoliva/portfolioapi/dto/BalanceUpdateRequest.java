package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Registra el saldo de una cuenta en una fecha (por defecto hoy). */
@Schema(description = "Saldo de una cuenta en una fecha")
public record BalanceUpdateRequest(
        @Schema(description = "Saldo de la cuenta en esa fecha", example = "2750.30")
        @NotNull BigDecimal balance,

        @Schema(description = "Fecha del saldo (no puede ser futura). Por defecto, hoy", example = "2026-11-30")
        @PastOrPresent LocalDate date,

        @Schema(description = "Notas libres", example = "Incluye la paga extra")
        @Size(max = 500) String notes
) {
}
