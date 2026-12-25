package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.RecurringTransaction;
import com.eduoliva.portfolioapi.entity.enums.Frequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

@Schema(description = "Ingreso o gasto recurrente")
public record RecurringTransactionResponse(
        Long id,
        TransactionType type,
        BigDecimal amount,
        String currency,
        String description,
        Frequency frequency,
        LocalDate startDate,
        LocalDate endDate,
        @Schema(description = "Fecha del proximo movimiento. `null` si ya ha terminado") LocalDate nextDate,
        @Schema(description = "Fecha del ultimo movimiento generado") LocalDate lastGeneratedDate,
        @Schema(description = "Importe equivalente al mes", example = "12.99") BigDecimal monthlyAmount,
        @Schema(description = "Importe equivalente al año", example = "155.88") BigDecimal annualAmount,
        boolean subscription,
        boolean active,
        Long categoryId,
        String categoryName,
        Long accountId,
        String accountName,
        String notes
) {
    public static RecurringTransactionResponse from(RecurringTransaction r) {
        Category c = r.getCategory();
        Account a = r.getAccount();
        BigDecimal annual = r.getAmount().multiply(r.getFrequency().timesPerYear());
        return new RecurringTransactionResponse(r.getId(), r.getType(), r.getAmount(), r.getCurrency(),
                r.getDescription(), r.getFrequency(), r.getStartDate(), r.getEndDate(), r.getNextDate(),
                r.getLastGeneratedDate(), annual.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP), annual,
                r.isSubscription(), r.isActive(),
                c != null ? c.getId() : null, c != null ? c.getName() : null,
                a != null ? a.getId() : null, a != null ? a.getName() : null,
                r.getNotes());
    }
}
