package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.BudgetRequest;
import com.eduoliva.portfolioapi.dto.BudgetResponse;
import com.eduoliva.portfolioapi.dto.BudgetStatusResponse;
import com.eduoliva.portfolioapi.service.BudgetService;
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
@RequestMapping("/api/budgets")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_BUDGETS)
public class BudgetController {

    private final BudgetService budgetService;

    @Operation(summary = "Listar presupuestos", description = "Se puede filtrar por año, por mes o por ambos.")
    @GetMapping
    public List<BudgetResponse> findAll(
            @Parameter(description = "Año", example = "2026") @RequestParam(required = false) Integer year,
            @Parameter(description = "Mes (1-12)", example = "11") @RequestParam(required = false) Integer month) {
        return budgetService.findAll(year, month);
    }

    @Operation(summary = "Estado de los presupuestos de un mes",
            description = "Compara cada presupuesto del mes con lo gastado realmente en su categoria: gastado, restante, porcentaje usado y si se ha superado el limite.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/status")
    public List<BudgetStatusResponse> status(
            @Parameter(description = "Año", example = "2026", required = true) @RequestParam int year,
            @Parameter(description = "Mes (1-12)", example = "11", required = true) @RequestParam int month) {
        return budgetService.status(year, month);
    }

    @Operation(summary = "Obtener un presupuesto")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public BudgetResponse findById(@Parameter(description = "Id del presupuesto") @PathVariable Long id) {
        return budgetService.findById(id);
    }

    @Operation(summary = "Crear un presupuesto",
            description = "Solo se pueden presupuestar categorias de gasto (`EXPENSE`), y solo puede haber un presupuesto por categoria y mes.")
    @ApiResponse(responseCode = "201", description = "Presupuesto creado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BudgetResponse create(@Valid @RequestBody BudgetRequest request) {
        return budgetService.create(request);
    }

    @Operation(summary = "Actualizar un presupuesto", description = "Sustituye todos los datos del presupuesto.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public BudgetResponse update(@Parameter(description = "Id del presupuesto") @PathVariable Long id,
                                 @Valid @RequestBody BudgetRequest request) {
        return budgetService.update(id, request);
    }

    @Operation(summary = "Eliminar un presupuesto")
    @ApiResponse(responseCode = "204", description = "Presupuesto eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del presupuesto") @PathVariable Long id) {
        budgetService.delete(id);
    }
}
