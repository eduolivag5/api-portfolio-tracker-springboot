package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Datos para crear o actualizar un presupuesto mensual")
public record BudgetRequest(
        @Schema(description = "Id de la categoria (debe ser de tipo `EXPENSE`)", example = "3")
        @NotNull Long categoryId,

        @Schema(description = "Año", example = "2026")
        @NotNull @Min(2000) @Max(2100) Integer year,

        @Schema(description = "Mes (1-12)", example = "11")
        @NotNull @Min(1) @Max(12) Integer month,

        @Schema(description = "Limite de gasto del mes, en la moneda base", example = "400.00")
        @NotNull @Positive BigDecimal amountLimit,

        @Schema(description = "Notas libres", example = "Incluye cenas fuera")
        @Size(max = 500) String notes
) {
}
