package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.InvestmentTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Datos para registrar o actualizar una operacion de inversion. Los importes van en la moneda del activo")
public record InvestmentTransactionRequest(
        @Schema(description = "Id del activo", example = "1")
        @NotNull Long assetId,

        @Schema(description = "Tipo: `BUY` (compra), `SELL` (venta), `DIVIDEND` (dividendo o cupon) o `SPLIT` (titulos nuevos recibidos sin coste)", example = "BUY")
        @NotNull InvestmentTransactionType type,

        @Schema(description = "Numero de titulos (admite fracciones). Obligatorio salvo en `DIVIDEND`. En `SPLIT`, solo los titulos nuevos: con 10 acciones y un split 2:1, 10", example = "5")
        @Positive BigDecimal quantity,

        @Schema(description = "Precio por titulo. Obligatorio en `BUY` y `SELL`", example = "210.00")
        @PositiveOrZero BigDecimal pricePerUnit,

        @Schema(description = "Importe bruto cobrado. Obligatorio en `DIVIDEND`", example = "12.50")
        @Positive BigDecimal grossAmount,

        @Schema(description = "Comisiones", example = "1.00")
        @PositiveOrZero BigDecimal fee,

        @Schema(description = "Impuestos o retenciones", example = "0.50")
        @PositiveOrZero BigDecimal tax,

        @Schema(description = "Fecha de la operacion", example = "2026-11-28")
        @NotNull LocalDate transactionDate,

        @Schema(description = "Id de la cuenta de valores (opcional)", example = "2")
        Long accountId,

        @Schema(description = "Notas libres", example = "Aportacion mensual")
        @Size(max = 500) String notes
) {
}
