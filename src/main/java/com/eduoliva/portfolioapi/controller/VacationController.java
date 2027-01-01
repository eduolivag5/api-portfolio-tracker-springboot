package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.VacationPlanRequest;
import com.eduoliva.portfolioapi.dto.VacationPlanResponse;
import com.eduoliva.portfolioapi.service.VacationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vacations")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_PLANNING)
public class VacationController {

    private final VacationService service;

    @Operation(summary = "Vacaciones de un año", description = "Dias que se tienen (24 si aun no se ha indicado) y los elegidos.")
    @GetMapping("/{year}")
    public VacationPlanResponse find(@Parameter(description = "Año", example = "2027") @PathVariable @Min(2000) @Max(2100) int year) {
        return service.find(year);
    }

    @Operation(summary = "Guardar las vacaciones de un año",
            description = "Sustituye los dias elegidos. Deben ser de ese año, no caer en fin de semana y no pasar de `allowance`.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @PutMapping("/{year}")
    public VacationPlanResponse save(@Parameter(description = "Año", example = "2027") @PathVariable @Min(2000) @Max(2100) int year,
                                     @Valid @RequestBody VacationPlanRequest request) {
        return service.save(year, request);
    }
}
