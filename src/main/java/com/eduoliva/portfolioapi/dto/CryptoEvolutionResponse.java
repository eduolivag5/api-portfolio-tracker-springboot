package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Evolucion diaria de la cartera de cripto: lo que valia cada dia y todo lo aportado y lo retirado hasta entonces. */
public record CryptoEvolutionResponse(
        @Schema(description = "Moneda de los importes", example = "EUR") String currency,
        @Schema(description = "Un punto por dia, del mas antiguo a hoy") List<Point> points,
        @Schema(description = "Monedas sin historico de precios: en ellas se usa el precio actual para todos los dias")
        List<String> withoutHistory) {

    public record Point(
            @Schema(description = "Dia", example = "2026-12-01") LocalDate date,
            @Schema(description = "Valor de la cartera ese dia (cantidad de cada moneda x su cierre)", example = "3612.50") BigDecimal value,
            @Schema(description = "Todo lo aportado hasta ese dia: suma de las compras (con comisiones)", example = "3400.00") BigDecimal contributed,
            @Schema(description = "Todo lo retirado hasta ese dia: suma de lo cobrado en ventas (sin comisiones)", example = "550.00") BigDecimal withdrawn) {
    }
}
