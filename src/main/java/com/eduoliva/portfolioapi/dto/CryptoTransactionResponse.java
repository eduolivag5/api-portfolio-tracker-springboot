package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.eduoliva.portfolioapi.entity.CryptoTransaction;
import com.eduoliva.portfolioapi.entity.enums.CryptoTransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Operacion cripto")
public record CryptoTransactionResponse(
        Long id,
        Long assetId,
        String assetSymbol,
        CryptoTransactionType type,
        BigDecimal quantity,
        BigDecimal pricePerUnit,
        @Schema(description = "Importe total en fiat (cantidad x precio por unidad). `null` si no hay precio") BigDecimal totalFiat,
        String fiatCurrency,
        BigDecimal fee,
        String feeCurrency,
        LocalDateTime transactionDate,
        String platform,
        String txHash,
        String notes
) {
    public static CryptoTransactionResponse from(CryptoTransaction t) {
        BigDecimal total = t.getPricePerUnit() != null ? t.getQuantity().multiply(t.getPricePerUnit()) : null;
        return new CryptoTransactionResponse(t.getId(), t.getAsset().getId(), t.getAsset().getSymbol(),
                t.getType(), t.getQuantity(), t.getPricePerUnit(), total, t.getFiatCurrency(),
                t.getFee(), t.getFeeCurrency(), t.getTransactionDate(), t.getPlatform(), t.getTxHash(),
                t.getNotes());
    }
}
