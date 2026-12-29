package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Schema(description = "Traspaso fijo entre cuentas propias. Una cuenta aparece a `null` si se ha borrado")
public record RecurringTransferResponse(
        Long id,
        Long fromAccountId,
        String fromAccountName,
        Long toAccountId,
        String toAccountName,
        BigDecimal amount,
        @Schema(description = "Moneda de la cuenta de origen") String currency,
        String description,
        Frequency frequency,
        LocalDate startDate,
        LocalDate endDate,
        @Schema(description = "Fecha del proximo traspaso. `null` si ya ha terminado") LocalDate nextDate,
        LocalDate lastGeneratedDate,
        @Schema(description = "Importe equivalente al mes", example = "300.00") BigDecimal monthlyAmount,
        @Schema(description = "Importe equivalente al año", example = "3600.00") BigDecimal annualAmount,
        boolean active,
        String notes
) {
    public static RecurringTransferResponse from(RecurringTransfer r) {
        Account from = r.getFromAccount();
        Account to = r.getToAccount();
        BigDecimal annual = r.getAmount().multiply(r.getFrequency().timesPerYear());
        return new RecurringTransferResponse(r.getId(),
                from != null ? from.getId() : null, from != null ? from.getName() : null,
                to != null ? to.getId() : null, to != null ? to.getName() : null,
                r.getAmount(), from != null ? from.getCurrency() : "EUR", r.getDescription(), r.getFrequency(),
                r.getStartDate(), r.getEndDate(), r.getNextDate(), r.getLastGeneratedDate(),
                annual.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP), annual, r.isActive(), r.getNotes());
    }
}
