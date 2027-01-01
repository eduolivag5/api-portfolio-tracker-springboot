package com.eduoliva.portfolioapi.dto;

import com.eduoliva.portfolioapi.entity.VacationPlan;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Vacaciones de un año")
public record VacationPlanResponse(
        @Schema(example = "2027") int year,
        @Schema(description = "Dias que se tienen", example = "24") int allowance,
        @Schema(description = "Dias elegidos, ordenados") List<LocalDate> days
) {
    public static VacationPlanResponse from(VacationPlan plan) {
        return new VacationPlanResponse(plan.getYear(), plan.getAllowance(), plan.getDayList());
    }
}
