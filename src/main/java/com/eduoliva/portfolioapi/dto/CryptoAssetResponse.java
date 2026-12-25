package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.eduoliva.portfolioapi.entity.CryptoAsset;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "Criptoactivo")
public record CryptoAssetResponse(
        Long id,
        String symbol,
        String name,
        String externalId,
        BigDecimal currentPrice,
        String priceCurrency,
        Instant priceUpdatedAt,
        String notes
) {
    public static CryptoAssetResponse from(CryptoAsset a) {
        return new CryptoAssetResponse(a.getId(), a.getSymbol(), a.getName(), a.getExternalId(),
                a.getCurrentPrice(), a.getPriceCurrency(), a.getPriceUpdatedAt(), a.getNotes());
    }
}
