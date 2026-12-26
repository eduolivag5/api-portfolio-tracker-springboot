package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Posicion en una cripto calculada a partir de sus operaciones, con el metodo del coste medio. */
@Schema(description = "Posicion en un criptoactivo, calculada a partir de sus operaciones con el metodo del coste medio")
public record CryptoHoldingResponse(
        @Schema(description = "Id del criptoactivo", example = "1") Long assetId,
        @Schema(description = "Simbolo", example = "BTC") String symbol,
        @Schema(description = "Nombre", example = "Bitcoin") String name,
        @Schema(description = "Cantidad en cartera (entradas - salidas - comisiones pagadas en la propia cripto)", example = "0.0425") BigDecimal quantity,
        @Schema(description = "Total gastado en compras, comisiones en fiat incluidas", example = "2850.00") BigDecimal totalInvested,
        @Schema(description = "Total cobrado en ventas, descontando comisiones en fiat", example = "500.00") BigDecimal totalSoldProceeds,
        @Schema(description = "Coste medio por unidad de lo que hay en cartera, en `priceCurrency`. `null` si no queda nada", example = "67058.8235294118") BigDecimal averageBuyPrice,
        @Schema(description = "Precio actual del criptoactivo, en `priceCurrency`. `null` si no se ha indicado", example = "85000.00") BigDecimal currentPrice,
        @Schema(description = "Valor actual de la posicion (cantidad x precio actual). `null` sin precio actual", example = "3612.50") BigDecimal currentValue,
        @Schema(description = "Coste de lo que hay en cartera", example = "2850.00") BigDecimal costBasis,
        @Schema(description = "Beneficio o perdida no realizada (valor actual - coste de lo que hay). `null` sin precio actual", example = "762.50") BigDecimal unrealizedProfitLoss,
        @Schema(description = "Beneficio o perdida de las ventas (cobrado - coste de lo vendido)", example = "120.00") BigDecimal realizedProfitLoss,
        @Schema(description = "Beneficio o perdida total (no realizado + realizado). `null` sin precio actual si aun queda cantidad", example = "882.50") BigDecimal totalProfitLoss,
        @Schema(description = "Moneda de los importes (invertido, ventas, valor, coste y beneficios)", example = "EUR") String currency,
        @Schema(description = "Moneda de los precios (actual y coste medio)", example = "USD") String priceCurrency
) {
}
