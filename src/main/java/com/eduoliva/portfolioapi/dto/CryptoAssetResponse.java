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
        String notes,
        @Schema(description = "Precio objetivo de venta por unidad (null sin objetivo)", example = "150000") BigDecimal targetPrice,
        @Schema(description = "Moneda del precio objetivo", example = "USD") String targetPriceCurrency,
        @Schema(description = "Si esta en favoritos", example = "false") boolean favorite
) {
    public static CryptoAssetResponse from(CryptoAsset a) {
        return new CryptoAssetResponse(a.getId(), a.getSymbol(), a.getName(), a.getExternalId(),
                a.getCurrentPrice(), a.getPriceCurrency(), a.getPriceUpdatedAt(), a.getNotes(),
                a.getTargetPrice(), a.getTargetPrice() == null ? null : a.getTargetPriceCurrency(), a.isFavorite());
    }
}
