package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Accion, ETF o fondo encontrado en Yahoo Finance")
public record MarketSearchResponse(
        @Schema(description = "Simbolo en Yahoo Finance", example = "0P00000RQC.F") String symbol,
        @Schema(description = "Nombre", example = "Vanguard Global Stock Index Inv EUR Acc") String name,
        @Schema(description = "Tipo", example = "MUTUAL_FUND") InvestmentAssetType type,
        @Schema(description = "Bolsa o mercado", example = "Frankfurt") String exchange,
        @Schema(description = "Id del activo si ya lo tienes dado de alta") Long assetId) {
}
