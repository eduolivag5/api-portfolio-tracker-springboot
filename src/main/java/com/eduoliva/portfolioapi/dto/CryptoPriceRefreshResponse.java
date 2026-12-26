package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(description = "Resultado de actualizar los precios de los criptoactivos")
public record CryptoPriceRefreshResponse(
        @Schema(description = "Precios obtenidos") List<Quote> quotes,
        @Schema(description = "Simbolos sin `externalId` de CoinMarketCap (no se pueden actualizar)", example = "[\"XYZ\"]")
        List<String> notLinked,
        @Schema(description = "Momento de la consulta") Instant refreshedAt
) {

    @Schema(description = "Precio actualizado de un criptoactivo")
    public record Quote(
            @Schema(description = "Id del criptoactivo", example = "1") Long assetId,
            @Schema(description = "Simbolo", example = "BTC") String symbol,
            @Schema(description = "Precio actual", example = "85000.00") BigDecimal price,
            @Schema(description = "Variacion en 24 h, en %", example = "-1.25") BigDecimal percentChange24h,
            @Schema(description = "Moneda del precio", example = "EUR") String currency
    ) {
    }
}
