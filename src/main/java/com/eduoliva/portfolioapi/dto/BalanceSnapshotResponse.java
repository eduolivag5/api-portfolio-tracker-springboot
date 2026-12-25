package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Saldo de una cuenta en una fecha")
public record BalanceSnapshotResponse(
        Long id,
        Long accountId,
        LocalDate date,
        BigDecimal balance,
        String notes
) {
    public static BalanceSnapshotResponse from(AccountBalanceSnapshot s) {
        return new BalanceSnapshotResponse(s.getId(), s.getAccount().getId(), s.getSnapshotDate(),
                s.getBalance(), s.getNotes());
    }
}
