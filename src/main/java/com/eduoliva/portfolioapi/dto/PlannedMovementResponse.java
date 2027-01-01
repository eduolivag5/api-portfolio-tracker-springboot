package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.Category;
import com.eduoliva.portfolioapi.entity.PlannedMovement;
import com.eduoliva.portfolioapi.entity.enums.PlanFrequency;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.YearMonth;

@Schema(description = "Ingreso o gasto planificado")
public record PlannedMovementResponse(
        Long id,
        TransactionType type,
        String name,
        @Schema(description = "Importe total (en los mensuales, el de cada mes)") BigDecimal amount,
        @Schema(description = "Tu parte en porcentaje si es compartido. Null = todo tuyo", example = "50") BigDecimal sharePercent,
        @Schema(description = "Lo que te toca a ti: el importe o tu parte") BigDecimal ownedAmount,
        String currency,
        PlanFrequency frequency,
        @Schema(type = "string", example = "2027-03") YearMonth startMonth,
        @Schema(type = "string", example = "2027-12") YearMonth endMonth,
        Long categoryId,
        String categoryName,
        boolean done,
        String notes) {

    public static PlannedMovementResponse from(PlannedMovement p) {
        Category c = p.getCategory();
        return new PlannedMovementResponse(p.getId(), p.getType(), p.getName(), p.getAmount(), p.getSharePercent(), p.ownedAmount(), p.getCurrency(), p.getFrequency(),
                YearMonth.from(p.getStartMonth()), p.getEndMonth() == null ? null : YearMonth.from(p.getEndMonth()),
                c != null ? c.getId() : null, c != null ? c.getName() : null, p.isDone(), p.getNotes());
    }
}
