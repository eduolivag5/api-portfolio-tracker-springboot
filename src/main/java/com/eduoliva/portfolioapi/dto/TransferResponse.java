package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.Transfer;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Traspaso entre cuentas propias. Una cuenta aparece a `null` si se ha borrado")
public record TransferResponse(
        Long id,
        Long fromAccountId,
        String fromAccountName,
        Long toAccountId,
        String toAccountName,
        BigDecimal amount,
        String currency,
        BigDecimal receivedAmount,
        String receivedCurrency,
        PaymentMethod method,
        LocalDate transferDate,
        String description,
        String notes,
        @Schema(description = "Id del traspaso fijo que lo genero, si lo hay") Long recurringTransferId
) {
    public static TransferResponse from(Transfer t) {
        Account from = t.getFromAccount();
        Account to = t.getToAccount();
        return new TransferResponse(t.getId(),
                from != null ? from.getId() : null, from != null ? from.getName() : null,
                to != null ? to.getId() : null, to != null ? to.getName() : null,
                t.getAmount(), t.getCurrency(), t.getReceivedAmount(), t.getReceivedCurrency(), t.getMethod(),
                t.getTransferDate(), t.getDescription(), t.getNotes(),
                t.getRecurringTransfer() != null ? t.getRecurringTransfer().getId() : null);
    }
}
