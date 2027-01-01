package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.PlannedMovementRequest;
import com.eduoliva.portfolioapi.dto.PlannedMovementResponse;
import com.eduoliva.portfolioapi.service.PlannedMovementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/planned-movements")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_PLANNING)
public class PlannedMovementController {

    private final PlannedMovementService service;

    @Operation(summary = "Listar ingresos y gastos planificados", description = "Con `year`, solo los que caen en ese año (los mensuales, si algun mes suyo es de ese año).")
    @GetMapping
    public List<PlannedMovementResponse> findAll(
            @Parameter(description = "Año", example = "2027") @RequestParam(required = false) Integer year) {
        return service.findAll(year);
    }

    @Operation(summary = "Obtener un movimiento planificado")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public PlannedMovementResponse findById(@Parameter(description = "Id del movimiento planificado") @PathVariable Long id) {
        return service.findById(id);
    }

    @Operation(summary = "Planificar un ingreso o un gasto",
            description = "Puntual (`ONCE`, en un mes) o mensual (`MONTHLY`, desde un mes hasta otro o sin fin). Los ingresos suman y los gastos restan en la prevision del patrimonio. La categoria, si se indica, debe ser del mismo tipo.")
    @ApiResponse(responseCode = "201", description = "Movimiento planificado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PlannedMovementResponse create(@Valid @RequestBody PlannedMovementRequest request) {
        return service.create(request);
    }

    @Operation(summary = "Actualizar un movimiento planificado", description = "Sustituye todos sus datos.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public PlannedMovementResponse update(@Parameter(description = "Id del movimiento planificado") @PathVariable Long id,
                                         @Valid @RequestBody PlannedMovementRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Eliminar un movimiento planificado")
    @ApiResponse(responseCode = "204", description = "Movimiento planificado eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del movimiento planificado") @PathVariable Long id) {
        service.delete(id);
    }
}
