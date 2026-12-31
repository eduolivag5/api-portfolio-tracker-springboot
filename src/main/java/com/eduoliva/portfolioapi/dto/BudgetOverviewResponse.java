package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;

@Schema(description = "Como va el presupuesto: este mes y los anteriores")
public record BudgetOverviewResponse(
        @Schema(description = "Los meses, del mas antiguo al actual (incluido)") List<MonthStatus> months,
        CurrentMonth current,
        @Schema(description = "Meses cerrados seguidos (hasta el anterior al actual) que cumplieron todos sus objetivos", example = "3") int streak,
        @Schema(description = "Meses cerrados con algun objetivo", example = "8") int monthsEvaluated,
        @Schema(description = "De ellos, los que cumplieron todos", example = "6") int monthsMet,
        @Schema(description = "Ahorro medio de los meses cerrados", example = "412.50") BigDecimal averageSavings,
        @Schema(description = "Gasto medio de los meses cerrados", example = "1530.20") BigDecimal averageExpense
) {

    @Schema(description = "Un mes: lo que entro, lo que salio y si cumplio sus objetivos")
    public record MonthStatus(
            @Schema(example = "2026-11") YearMonth month,
            BigDecimal income,
            BigDecimal expense,
            @Schema(description = "Ingresos menos gastos") BigDecimal savings,
            @Schema(description = "Objetivo de ahorro de ese mes; `null` si no tenia") BigDecimal savingsGoal,
            @Schema(description = "Si cumplio el objetivo de ahorro; `null` si no tenia o si es el mes actual (aun no ha acabado)") Boolean savingsMet,
            List<CategoryStatus> categories,
            @Schema(description = "Si cumplio todos sus objetivos; `null` si no tenia ninguno o si es el mes actual") Boolean allMet
    ) {
    }

    @Schema(description = "Limite de una categoria en un mes")
    public record CategoryStatus(
            Long categoryId,
            String categoryName,
            String categoryIcon,
            BigDecimal limit,
            BigDecimal spent,
            @Schema(description = "Limite menos gastado (negativo si se ha pasado)") BigDecimal remaining,
            @Schema(description = "Si lo gastado supera el limite") boolean exceeded
    ) {
    }

    @Schema(description = "El mes en curso, con lo que queda por venir")
    public record CurrentMonth(
            @Schema(example = "31") int daysInMonth,
            @Schema(description = "Dias que quedan, contando hoy", example = "12") int daysLeft,
            @Schema(description = "Ingresos recurrentes que aun no han llegado este mes") BigDecimal pendingIncome,
            @Schema(description = "Gastos recurrentes que aun no se han cobrado este mes") BigDecimal pendingExpense,
            @Schema(description = "Ahorro al acabar el mes si no se gasta nada mas que los recurrentes pendientes") BigDecimal projectedSavings,
            @Schema(description = "Lo que se puede gastar hasta fin de mes cumpliendo el objetivo de ahorro (sin objetivo, hasta quedarse en 0); negativo si ya no llega") BigDecimal canSpend,
            @Schema(description = "canSpend repartido entre los dias que quedan") BigDecimal canSpendPerDay
    ) {
    }
}
