package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.TradeSide;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Compra o venta recurrente de una cripto o de una accion, ETF o fondo")
public record RecurringInvestmentRequest(
        @Schema(description = "Id de la cripto (o vacio si es una accion, ETF o fondo)", example = "1") Long cryptoAssetId,
        @Schema(description = "Id de la accion, ETF o fondo (o vacio si es una cripto)") Long investmentAssetId,
        @Schema(description = "`BUY` (compra) o `SELL` (venta)", example = "BUY") @NotNull TradeSide side,
        @Schema(description = "Importe de cada operacion, sin comisiones (o vacio si va por cantidad)", example = "100") @Positive BigDecimal amount,
        @Schema(description = "Cantidad de cada operacion (o vacio si va por importe)", example = "0.001") @Positive BigDecimal quantity,
        @Schema(description = "Moneda del importe en cripto (EUR o USD). En acciones y fondos se usa la de cotizacion", example = "EUR")
        @Pattern(regexp = "^[A-Z]{3}$") String currency,
        @Schema(description = "Comision de cada operacion, en la misma moneda", example = "0.50") @PositiveOrZero BigDecimal fee,
        @Schema(description = "Exchange o broker", example = "Binance") @Size(max = 100) String platform,
        @Schema(description = "Periodicidad", example = "MONTHLY") @NotNull Frequency frequency,
        @Schema(description = "Primera operacion; fija el dia de las siguientes", example = "2026-01-05") @NotNull LocalDate startDate,
        @Schema(description = "Ultimo dia en que puede repetirse (vacio = sin fin)") LocalDate endDate,
        @Schema(description = "False para dejarla en pausa", example = "true") Boolean active,
        @Schema(description = "Notas libres") @Size(max = 500) String notes) {
}
