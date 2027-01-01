package com.eduoliva.portfolioapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Vacaciones de un año: cuantos dias se tienen y cuales se cogen")
public record VacationPlanRequest(
        @Schema(description = "Dias de vacaciones que se tienen ese año", example = "24")
        @NotNull @Min(0) @Max(366) Integer allowance,

        @Schema(description = "Dias elegidos (laborables del año). Sustituyen a los que hubiera", example = "[\"2027-08-02\", \"2027-08-03\"]")
        @NotNull @Size(max = 366) List<@NotNull LocalDate> days
) {
}
