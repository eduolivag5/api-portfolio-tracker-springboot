package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Datos para registrar o actualizar una operacion cripto")
public record CryptoTransactionRequest(
        @Schema(description = "Id del criptoactivo", example = "1")
        @NotNull Long assetId,

        @Schema(description = """
                Tipo de operacion: `BUY` (compra con fiat), `SELL` (venta a fiat), `TRANSFER_IN` (entrada desde fuera), \
                `TRANSFER_OUT` (salida hacia fuera), `STAKING_REWARD` (recompensa, coste 0), `AIRDROP` (coste 0)""",
                example = "BUY")
        @NotNull CryptoTransactionType type,

        @Schema(description = "Cantidad de cripto", example = "0.015")
        @NotNull @Positive BigDecimal quantity,

        @Schema(description = "Precio por unidad en fiat. Obligatorio en `BUY` y `SELL`", example = "84000.00")
        @PositiveOrZero BigDecimal pricePerUnit,

        @Schema(description = "Moneda fiat del precio (ISO 4217). Por defecto `EUR`", example = "EUR")
        @Pattern(regexp = "^[A-Z]{3}$", message = "debe ser un codigo ISO de 3 letras (ej. EUR)") String fiatCurrency,

        @Schema(description = "Comision pagada", example = "1.50")
        @PositiveOrZero BigDecimal fee,

        @Schema(description = "Moneda de la comision: fiat (p. ej. `EUR`) o la propia cripto (p. ej. `BTC`). Obligatoria si hay `fee`",
                example = "EUR")
        @Size(max = 20) String feeCurrency,

        @Schema(description = "Fecha y hora de la operacion", example = "2026-11-28T18:30:00")
        @NotNull LocalDateTime transactionDate,

        @Schema(description = "Exchange o wallet donde se hizo", example = "Binance")
        @Size(max = 100) String platform,

        @Schema(description = "Hash de la transaccion en la blockchain", example = "0x3f5a...")
        @Size(max = 150) String txHash,

        @Schema(description = "Notas libres", example = "Compra periodica mensual")
        @Size(max = 500) String notes
) {
}
