package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

@Schema(description = "Nuevo precio de un criptoactivo")
public record CryptoPriceUpdateRequest(
        @Schema(description = "Precio actual por unidad, en la moneda del criptoactivo", example = "87250.50")
        @NotNull @PositiveOrZero BigDecimal price
) {
}
