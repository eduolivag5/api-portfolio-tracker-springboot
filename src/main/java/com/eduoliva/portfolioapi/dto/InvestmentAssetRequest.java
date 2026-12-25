package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Datos para crear o actualizar un activo de inversion")
public record InvestmentAssetRequest(
        @Schema(description = "Ticker o identificador unico (se guarda en mayusculas)", example = "AAPL")
        @NotBlank @Size(max = 20) String symbol,

        @Schema(description = "ISIN", example = "US0378331005")
        @Pattern(regexp = "^[A-Z]{2}[A-Z0-9]{9}[0-9]$", message = "debe ser un ISIN de 12 caracteres (ej. US0378331005)") String isin,

        @Schema(description = "Nombre", example = "Apple Inc.")
        @NotBlank @Size(max = 150) String name,

        @Schema(description = "Tipo: `STOCK` (accion), `ETF`, `MUTUAL_FUND` (fondo), `BOND` (bono) u `OTHER`", example = "STOCK")
        @NotNull InvestmentAssetType type,

        @Schema(description = "Moneda de cotizacion (ISO 4217). Por defecto `EUR`. No se puede cambiar si ya hay operaciones", example = "USD")
        @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. EUR)") String currency,

        @Schema(description = "Precio actual por titulo", example = "230.50")
        @PositiveOrZero BigDecimal currentPrice,

        @Schema(description = "Notas libres", example = "Largo plazo")
        @Size(max = 500) String notes
) {
}
