package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Nuevo tipo de cambio de una divisa")
public record ExchangeRateUpdateRequest(
        @Schema(description = "Valor de 1 unidad de la divisa en la moneda base", example = "0.86")
        @NotNull @Positive BigDecimal rate,

        @Schema(description = "Fecha desde la que se aplica (no puede ser futura). Por defecto, hoy", example = "2026-12-25")
        @PastOrPresent LocalDate date
) {
}
