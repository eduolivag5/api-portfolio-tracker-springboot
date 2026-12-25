package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.MonthlySummary;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "Resumen de ingresos, gastos y ahorro de un mes")
public record MonthlySummaryResponse(
        @Schema(description = "Id del resumen", example = "12") Long id,
        @Schema(description = "Año", example = "2026") int year,
        @Schema(description = "Mes (1-12)", example = "11") int month,
        @Schema(description = "Suma de ingresos del mes", example = "2400.00") BigDecimal totalIncome,
        @Schema(description = "Suma de gastos del mes", example = "1650.00") BigDecimal totalExpenses,
        @Schema(description = "Ahorro neto (ingresos - gastos)", example = "750.00") BigDecimal netSavings,
        @Schema(description = "Tasa de ahorro en % (ahorro neto / ingresos x 100). `null` si no hubo ingresos", example = "31.25") BigDecimal savingsRate,
        @Schema(description = "Suma de los saldos de todas las cuentas a final de mes, restando las deudas (ultimo saldo registrado de cada una)", example = "15230.45") BigDecimal accountsBalance,
        @Schema(description = "Notas libres del mes", example = "Mes con gastos extra por vacaciones") String notes,
        @Schema(description = "Fecha de la ultima actualizacion") Instant updatedAt
) {
    public static MonthlySummaryResponse from(MonthlySummary m) {
        return new MonthlySummaryResponse(m.getId(), m.getYear(), m.getMonth(), m.getTotalIncome(),
                m.getTotalExpenses(), m.getNetSavings(), m.getSavingsRate(), m.getAccountsBalance(),
                m.getNotes(), m.getUpdatedAt());
    }
}
