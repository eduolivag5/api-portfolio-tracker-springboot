package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Tipo de cambio de una divisa")
public record ExchangeRateRequest(
        @Schema(description = "Divisa (ISO 4217)", example = "USD")
        @NotNull @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. USD)") String currency,

        @Schema(description = "Valor de 1 unidad de la divisa en la moneda base. Con base `EUR`, 0.86 en `USD` significa 1 USD = 0.86 EUR", example = "0.86")
        @NotNull @Positive BigDecimal rate,

        @Schema(description = "Fecha desde la que se aplica (no puede ser futura). Por defecto, hoy", example = "2026-12-25")
        @PastOrPresent LocalDate date
) {
}
