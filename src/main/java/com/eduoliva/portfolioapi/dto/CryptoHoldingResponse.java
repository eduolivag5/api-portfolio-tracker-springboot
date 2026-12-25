package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Posicion actual en una cripto calculada a partir de sus transacciones. */
@Schema(description = "Posicion actual en un criptoactivo, calculada a partir de sus operaciones")
public record CryptoHoldingResponse(
        @Schema(description = "Id del criptoactivo", example = "1") Long assetId,
        @Schema(description = "Simbolo", example = "BTC") String symbol,
        @Schema(description = "Nombre", example = "Bitcoin") String name,
        @Schema(description = "Cantidad en cartera (entradas - salidas - comisiones pagadas en la propia cripto)", example = "0.0425") BigDecimal quantity,
        @Schema(description = "Total invertido en compras, comisiones en fiat incluidas", example = "2850.00") BigDecimal totalInvested,
        @Schema(description = "Total obtenido en ventas, descontando comisiones en fiat", example = "500.00") BigDecimal totalSoldProceeds,
        @Schema(description = "Precio medio de compra (total invertido / cantidad comprada). `null` si no hay compras", example = "67058.8235294118") BigDecimal averageBuyPrice,
        @Schema(description = "Precio actual del criptoactivo. `null` si no se ha indicado", example = "85000.00") BigDecimal currentPrice,
        @Schema(description = "Valor actual de la posicion (cantidad x precio actual). `null` sin precio actual", example = "3612.50") BigDecimal currentValue,
        @Schema(description = "Ganancia o perdida no realizada (valor actual - cantidad x precio medio de compra). `null` sin precio actual o sin compras", example = "762.50") BigDecimal unrealizedProfitLoss,
        @Schema(description = "Moneda de los importes", example = "EUR") String currency
) {
}
