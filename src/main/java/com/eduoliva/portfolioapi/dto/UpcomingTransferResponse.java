package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Traspaso fijo previsto")
public record UpcomingTransferResponse(
        @Schema(description = "Id del traspaso fijo", example = "1") Long recurringTransferId,
        LocalDate date,
        String description,
        BigDecimal amount,
        String currency,
        String fromAccountName,
        String toAccountName
) {
    public static UpcomingTransferResponse from(RecurringTransfer r, LocalDate date) {
        return new UpcomingTransferResponse(r.getId(), date, r.getDescription(), r.getAmount(),
                r.getFromAccount().getCurrency(), r.getFromAccount().getName(), r.getToAccount().getName());
    }
}
