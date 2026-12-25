package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Datos para crear o actualizar un criptoactivo")
public record CryptoAssetRequest(
        @Schema(description = "Simbolo unico (se guarda en mayusculas)", example = "BTC")
        @NotBlank @Size(max = 20) String symbol,

        @Schema(description = "Nombre", example = "Bitcoin")
        @NotBlank @Size(max = 100) String name,

        @Schema(description = "Identificador en un proveedor externo de precios", example = "bitcoin")
        @Size(max = 100) String externalId,

        @Schema(description = "Precio actual por unidad", example = "85000.00")
        @PositiveOrZero BigDecimal currentPrice,

        @Schema(description = "Moneda del precio (ISO 4217). Por defecto `EUR`", example = "EUR")
        @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. EUR)") String priceCurrency,

        @Schema(description = "Notas libres", example = "Guardado en cold wallet")
        @Size(max = 500) String notes
) {
}
