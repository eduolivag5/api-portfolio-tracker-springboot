package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.entity.enums.Frequency;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Schema(description = "Cuenta")
public record AccountResponse(
        Long id,
        String name,
        AccountType type,
        String institution,
        String currency,
        BigDecimal currentBalance,
        boolean active,
        @Schema(description = "Si es una deuda: su saldo es lo pendiente de pagar y resta en los totales") boolean liability,
        BigDecimal annualInterestRate,
        Frequency interestFrequency,
        BigDecimal initialAmount,
        LocalDate openingDate,
        LocalDate maturityDate,
        BigDecimal monthlyPayment,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
    public static AccountResponse from(Account a) {
        return new AccountResponse(a.getId(), a.getName(), a.getType(), a.getInstitution(), a.getCurrency(),
                a.getCurrentBalance(), a.isActive(), a.getType().isLiability(),
                a.getAnnualInterestRate(), a.getInterestFrequency(), a.getInitialAmount(), a.getOpeningDate(),
                a.getMaturityDate(), a.getMonthlyPayment(), a.getNotes(), a.getCreatedAt(), a.getUpdatedAt());
    }
}
