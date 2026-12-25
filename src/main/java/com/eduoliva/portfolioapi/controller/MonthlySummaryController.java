package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.MonthlySummaryResponse;
import com.eduoliva.portfolioapi.service.MonthlySummaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/monthly-summaries")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_SUMMARIES)
public class MonthlySummaryController {

    private final MonthlySummaryService summaryService;

    @Operation(summary = "Evolucion de los ultimos meses",
            description = "Resumenes guardados de los ultimos N meses (incluido el actual). Los meses que nunca se han calculado no aparecen; usa los endpoints de recalculo para generarlos.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping
    public List<MonthlySummaryResponse> evolution(
            @Parameter(description = "Numero de meses (1-240)")
            @RequestParam(defaultValue = "12") @Min(1) @Max(240) int months) {
        return summaryService.evolution(months);
    }

    @Operation(summary = "Obtener el resumen de un mes", description = "Devuelve 404 si el resumen de ese mes no se ha calculado nunca.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{year}/{month}")
    public MonthlySummaryResponse find(@Parameter(description = "Año", example = "2026") @PathVariable int year,
                                       @Parameter(description = "Mes (1-12)", example = "11") @PathVariable int month) {
        return summaryService.find(year, month);
    }

    @Operation(summary = "Recalcular el resumen de un mes",
            description = "Calcula (o crea si no existe) el resumen del mes a partir de sus movimientos y del saldo de las cuentas a fin de mes. Conserva las notas.")
    @PostMapping("/{year}/{month}/recalculate")
    public MonthlySummaryResponse recalculate(@Parameter(description = "Año", example = "2026") @PathVariable int year,
                                              @Parameter(description = "Mes (1-12)", example = "11") @PathVariable int month) {
        return summaryService.recalculate(year, month);
    }

    @Operation(summary = "Recalcular los ultimos meses",
            description = "Recalcula (o crea) los resumenes de los ultimos N meses, incluido el actual, y los devuelve en orden cronologico.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @PostMapping("/recalculate")
    public List<MonthlySummaryResponse> recalculateLast(
            @Parameter(description = "Numero de meses (1-240)")
            @RequestParam(defaultValue = "12") @Min(1) @Max(240) int months) {
        return summaryService.recalculateLast(months);
    }

    @Operation(summary = "Actualizar las notas de un mes",
            description = "Sustituye las notas del resumen. Enviar `notes` a `null` las borra.")
    @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Objeto con la propiedad `notes`", required = true,
            content = @Content(mediaType = "application/json",
                    examples = @ExampleObject(value = "{ \"notes\": \"Mes con gastos extra por vacaciones\" }")))
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @PatchMapping("/{year}/{month}/notes")
    public MonthlySummaryResponse updateNotes(@Parameter(description = "Año", example = "2026") @PathVariable int year,
                                              @Parameter(description = "Mes (1-12)", example = "11") @PathVariable int month,
                                              @RequestBody Map<String, String> body) {
        return summaryService.updateNotes(year, month, body.get("notes"));
    }
}
