package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.enums.BudgetRuleKind;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.YearMonth;

@Schema(description = "Objetivo mensual: ahorro o limite de gasto de una categoria")
public record BudgetRuleRequest(
        @Schema(description = "`SAVINGS` (ahorrar al menos) o `CATEGORY` (gastar como mucho en una categoria)", example = "SAVINGS")
        @NotNull BudgetRuleKind kind,

        @Schema(description = "Categoria de gasto (solo con `CATEGORY`)", example = "3")
        Long categoryId,

        @Schema(description = "Cantidad al mes, en la moneda base", example = "500.00")
        @NotNull @Positive BigDecimal amount,

        @Schema(description = "Mes desde el que vale (`yyyy-MM`); por defecto, el actual. Uno pasado sirve para juzgar tambien esos meses. Solo al crear.", example = "2026-01")
        YearMonth startMonth
) {
}
