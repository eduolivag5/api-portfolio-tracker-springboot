package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.entity.enums.InvestmentAssetType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "Activo de inversion")
public record InvestmentAssetResponse(
        Long id,
        String symbol,
        String isin,
        String name,
        InvestmentAssetType type,
        String currency,
        BigDecimal currentPrice,
        Instant priceUpdatedAt,
        String notes,
        @Schema(description = "Simbolo en Yahoo Finance; null si el precio se pone a mano", example = "AAPL") String priceSymbol,
        @Schema(description = "Variacion del precio en la ultima sesion, en %", example = "-0.98") BigDecimal dayChangePercent,
        @Schema(description = "Precio objetivo de venta por titulo (null sin objetivo)", example = "400") BigDecimal targetPrice,
        @Schema(description = "Moneda del precio objetivo", example = "USD") String targetPriceCurrency
) {
    public static InvestmentAssetResponse from(InvestmentAsset a) {
        return new InvestmentAssetResponse(a.getId(), a.getSymbol(), a.getIsin(), a.getName(), a.getType(),
                a.getCurrency(), a.getCurrentPrice(), a.getPriceUpdatedAt(), a.getNotes(), a.getPriceSymbol(),
                a.getDayChangePercent(), a.getTargetPrice(), a.getTargetPrice() == null ? null : a.getTargetPriceCurrency());
    }
}
