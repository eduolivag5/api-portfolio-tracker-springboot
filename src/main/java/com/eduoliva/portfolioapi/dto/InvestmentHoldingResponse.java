package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Posicion actual en un activo, calculada a partir de sus operaciones con precio medio ponderado")
public record InvestmentHoldingResponse(
        @Schema(description = "Id del activo", example = "1") Long assetId,
        @Schema(description = "Ticker", example = "AAPL") String symbol,
        @Schema(description = "Nombre", example = "Apple Inc.") String name,
        @Schema(description = "Tipo de activo", example = "STOCK") InvestmentAssetType type,
        @Schema(description = "Titulos en cartera", example = "15") BigDecimal quantity,
        @Schema(description = "Coste de los titulos en cartera, comisiones e impuestos de compra incluidos", example = "3000.00") BigDecimal costBasis,
        @Schema(description = "Coste medio por titulo. `null` sin titulos en cartera", example = "200.000000") BigDecimal averageCost,
        @Schema(description = "Precio actual. `null` si no se ha indicado", example = "230.50") BigDecimal currentPrice,
        @Schema(description = "Valor actual. `null` sin precio actual", example = "3457.50") BigDecimal currentValue,
        @Schema(description = "Ganancia o perdida no realizada. `null` sin precio actual", example = "457.50") BigDecimal unrealizedProfitLoss,
        @Schema(description = "Ganancia o perdida de las ventas, descontando comisiones e impuestos", example = "120.00") BigDecimal realizedProfitLoss,
        @Schema(description = "Dividendos cobrados, descontando comisiones y retenciones", example = "35.20") BigDecimal netDividends,
        @Schema(description = "Moneda de los importes", example = "USD") String currency
) {
}
