package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.BudgetRule;
import com.eduoliva.portfolioapi.entity.enums.BudgetRuleKind;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.YearMonth;

@Schema(description = "Objetivo mensual")
public record BudgetRuleResponse(
        Long id,
        BudgetRuleKind kind,
        Long categoryId,
        String categoryName,
        String categoryIcon,
        @Schema(example = "500.00") BigDecimal amount,
        @Schema(description = "Primer mes en que vale", example = "2026-01") YearMonth startMonth,
        @Schema(description = "Ultimo mes en que vale; `null` si sigue vigente") YearMonth endMonth
) {
    public static BudgetRuleResponse from(BudgetRule r) {
        return new BudgetRuleResponse(r.getId(), r.getKind(),
                r.getCategory() != null ? r.getCategory().getId() : null,
                r.getCategory() != null ? r.getCategory().getName() : null,
                r.getCategory() != null ? r.getCategory().getIcon() : null,
                r.getAmount(), YearMonth.from(r.getStartMonth()),
                r.getEndMonth() != null ? YearMonth.from(r.getEndMonth()) : null);
    }
}
