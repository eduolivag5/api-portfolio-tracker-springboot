package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import com.eduoliva.portfolioapi.entity.Budget;

import java.math.BigDecimal;

@Schema(description = "Presupuesto mensual de una categoria")
public record BudgetResponse(
        Long id,
        Long categoryId,
        String categoryName,
        int year,
        int month,
        BigDecimal amountLimit,
        String notes
) {
    public static BudgetResponse from(Budget b) {
        return new BudgetResponse(b.getId(), b.getCategory().getId(), b.getCategory().getName(),
                b.getYear(), b.getMonth(), b.getAmountLimit(), b.getNotes());
    }
}
