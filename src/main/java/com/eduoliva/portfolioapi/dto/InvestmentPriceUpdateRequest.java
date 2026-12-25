package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

@Schema(description = "Nuevo precio de un activo de inversion")
public record InvestmentPriceUpdateRequest(
        @Schema(description = "Precio actual por titulo, en la moneda del activo", example = "235.10")
        @NotNull @PositiveOrZero BigDecimal price
) {
}
