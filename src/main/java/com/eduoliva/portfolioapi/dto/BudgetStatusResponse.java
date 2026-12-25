package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

/** Presupuesto vs gasto real de una categoria en un mes. */
@Schema(description = "Presupuesto frente a gasto real de una categoria en un mes")
public record BudgetStatusResponse(
        @Schema(description = "Id del presupuesto", example = "7") Long budgetId,
        @Schema(description = "Id de la categoria", example = "3") Long categoryId,
        @Schema(description = "Nombre de la categoria", example = "Supermercado") String categoryName,
        @Schema(description = "Año", example = "2026") int year,
        @Schema(description = "Mes (1-12)", example = "11") int month,
        @Schema(description = "Limite de gasto del mes", example = "400.00") BigDecimal amountLimit,
        @Schema(description = "Gasto real del mes en la categoria", example = "312.45") BigDecimal spent,
        @Schema(description = "Limite menos gasto (negativo si se ha superado)", example = "87.55") BigDecimal remaining,
        @Schema(description = "Porcentaje del limite consumido", example = "78.11") BigDecimal percentageUsed,
        @Schema(description = "`true` si el gasto supera el limite", example = "false") boolean exceeded
) {
}
