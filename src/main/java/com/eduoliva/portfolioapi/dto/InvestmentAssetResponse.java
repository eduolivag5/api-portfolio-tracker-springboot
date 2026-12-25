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
        String notes
) {
    public static InvestmentAssetResponse from(InvestmentAsset a) {
        return new InvestmentAssetResponse(a.getId(), a.getSymbol(), a.getIsin(), a.getName(), a.getType(),
                a.getCurrency(), a.getCurrentPrice(), a.getPriceUpdatedAt(), a.getNotes());
    }
}
