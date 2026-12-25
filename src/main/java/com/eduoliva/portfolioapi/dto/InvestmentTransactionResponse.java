package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.InvestmentTransaction;
import com.eduoliva.portfolioapi.entity.enums.InvestmentTransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Operacion de inversion")
public record InvestmentTransactionResponse(
        Long id,
        Long assetId,
        String assetSymbol,
        InvestmentTransactionType type,
        BigDecimal quantity,
        BigDecimal pricePerUnit,
        BigDecimal grossAmount,
        BigDecimal fee,
        BigDecimal tax,
        String currency,
        LocalDate transactionDate,
        Long accountId,
        String accountName,
        String notes
) {
    public static InvestmentTransactionResponse from(InvestmentTransaction t) {
        Account a = t.getAccount();
        return new InvestmentTransactionResponse(t.getId(), t.getAsset().getId(), t.getAsset().getSymbol(),
                t.getType(), t.getQuantity(), t.getPricePerUnit(), t.getGrossAmount(), t.getFee(), t.getTax(),
                t.getAsset().getCurrency(), t.getTransactionDate(),
                a != null ? a.getId() : null, a != null ? a.getName() : null, t.getNotes());
    }
}
