package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

@Schema(description = "Precio objetivo de venta de un criptoactivo, accion o fondo")
public record CryptoTargetPriceRequest(
        @Schema(description = "Precio por unidad al que se quiere vender; vacio para quitar el objetivo", example = "150000")
        @Positive BigDecimal price,
        @Schema(description = "Moneda del precio objetivo (EUR o USD)", example = "USD")
        @Pattern(regexp = "EUR|USD", message = "La moneda debe ser EUR o USD") String currency
) {
}
