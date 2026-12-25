package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Cobro o pago previsto")
public record UpcomingTransactionResponse(
        @Schema(description = "Id del recurrente", example = "2") Long recurringTransactionId,
        LocalDate date,
        TransactionType type,
        String description,
        BigDecimal amount,
        String currency,
        boolean subscription
) {
    public static UpcomingTransactionResponse from(RecurringTransaction r, LocalDate date) {
        return new UpcomingTransactionResponse(r.getId(), date, r.getType(), r.getDescription(), r.getAmount(),
                r.getCurrency(), r.isSubscription());
    }
}
