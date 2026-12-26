package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Criptomoneda del mercado (CoinMarketCap), para buscarla y darla de alta")
public record CryptoMarketCoinResponse(
        @Schema(description = "Id en CoinMarketCap. Se guarda como `externalId` del criptoactivo", example = "1") String cmcId,
        @Schema(description = "Simbolo", example = "BTC") String symbol,
        @Schema(description = "Nombre", example = "Bitcoin") String name,
        @Schema(description = "Puesto por capitalizacion", example = "1") Integer rank,
        @Schema(description = "Precio actual. `null` si la busqueda no lo incluye", example = "85000.00") BigDecimal price,
        @Schema(description = "Variacion del precio en 24 h, en %", example = "-1.25") BigDecimal percentChange24h,
        @Schema(description = "Moneda del precio", example = "EUR") String currency,
        @Schema(description = "Logo (64x64) en el CDN de CoinMarketCap") String logoUrl
) {

    /** Los logos de CoinMarketCap siguen siempre este patron segun el id. */
    public static String logoUrl(String cmcId) {
        return "https://s2.coinmarketcap.com/static/img/coins/64x64/" + cmcId + ".png";
    }
}
