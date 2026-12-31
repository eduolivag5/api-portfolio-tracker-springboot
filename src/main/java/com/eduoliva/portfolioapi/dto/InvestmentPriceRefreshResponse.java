package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Schema(description = "Resultado de poner al dia los precios de acciones, ETF y fondos")
public record InvestmentPriceRefreshResponse(
        @Schema(description = "Precios actualizados") List<Quote> quotes,
        @Schema(description = "Simbolos con precio a mano (sin simbolo de Yahoo Finance)") List<String> notLinked,
        @Schema(description = "Cuando se consultaron") Instant refreshedAt) {

    public record Quote(Long assetId, String symbol, BigDecimal price, BigDecimal changePercent, String currency) {
    }
}
