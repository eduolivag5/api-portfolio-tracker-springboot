package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.CryptoAsset;
import com.eduoliva.portfolioapi.entity.InvestmentAsset;
import com.eduoliva.portfolioapi.entity.RecurringInvestment;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.TradeSide;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Compra o venta recurrente")
public record RecurringInvestmentResponse(
        Long id,
        Long cryptoAssetId,
        Long investmentAssetId,
        @Schema(description = "Simbolo del activo", example = "BTC") String symbol,
        @Schema(description = "Nombre del activo", example = "Bitcoin") String name,
        @Schema(description = "`CRYPTO`, `STOCK`, `ETF`, `MUTUAL_FUND`, `BOND` u `OTHER`", example = "CRYPTO") String assetType,
        @Schema(description = "Id de CoinMarketCap (para el logo de las cripto)") String externalId,
        TradeSide side,
        BigDecimal amount,
        BigDecimal quantity,
        String currency,
        BigDecimal fee,
        String platform,
        Frequency frequency,
        LocalDate startDate,
        LocalDate endDate,
        @Schema(description = "Proxima operacion (null si ya ha terminado)") LocalDate nextDate,
        LocalDate lastGeneratedDate,
        boolean active,
        @Schema(description = "Por que se paro sola") String lastError,
        String notes) {

    public static RecurringInvestmentResponse from(RecurringInvestment r) {
        CryptoAsset c = r.getCryptoAsset();
        InvestmentAsset i = r.getInvestmentAsset();
        return new RecurringInvestmentResponse(r.getId(), c != null ? c.getId() : null, i != null ? i.getId() : null,
                c != null ? c.getSymbol() : i != null ? i.getSymbol() : null,
                c != null ? c.getName() : i != null ? i.getName() : null,
                c != null ? "CRYPTO" : i != null ? i.getType().name() : null,
                c != null ? c.getExternalId() : null,
                r.getSide(), r.getAmount(), r.getQuantity(), r.getCurrency(), r.getFee(), r.getPlatform(),
                r.getFrequency(), r.getStartDate(), r.getEndDate(), r.getNextDate(), r.getLastGeneratedDate(),
                r.isActive(), r.getLastError(), r.getNotes());
    }
}
