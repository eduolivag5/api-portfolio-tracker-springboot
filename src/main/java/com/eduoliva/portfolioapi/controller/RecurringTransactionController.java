package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.RecurringSummaryResponse;
import com.eduoliva.portfolioapi.dto.RecurringTransactionRequest;
import com.eduoliva.portfolioapi.dto.RecurringTransactionResponse;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.dto.UpcomingTransactionResponse;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.RecurringTransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
@RequestMapping("/api/recurring-transactions")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_RECURRING)
public class RecurringTransactionController {

    private final RecurringTransactionService recurringService;

    @Operation(summary = "Listar recurrentes y suscripciones",
            description = "Ordenados por descripcion. Con `subscription=true` devuelve solo las suscripciones.")
    @GetMapping
    public List<RecurringTransactionResponse> findAll(
            @Parameter(description = "Solo suscripciones (`true`) o solo el resto (`false`)")
            @RequestParam(required = false) Boolean subscription,
            @Parameter(description = "Solo activos (`true`) o solo en pausa (`false`)")
            @RequestParam(required = false) Boolean active,
            @Parameter(description = "Ingreso o gasto")
            @RequestParam(required = false) TransactionType type) {
        return recurringService.findAll(subscription, active, type);
    }

    @Operation(summary = "Resumen de ingresos y gastos fijos",
            description = "Total mensual equivalente de los recurrentes vigentes y coste mensual y anual de las suscripciones, por moneda. Un pago anual de 120 cuenta como 10 al mes.")
    @GetMapping("/summary")
    public List<RecurringSummaryResponse> summary() {
        return recurringService.summary();
    }

    @Operation(summary = "Proximos cobros y pagos", description = "Repeticiones previstas en los proximos dias, por fecha.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/upcoming")
    public List<UpcomingTransactionResponse> upcoming(
            @Parameter(description = "Dias a partir de hoy (1-366)", example = "30")
            @RequestParam(defaultValue = "30") @Min(1) @Max(366) int days) {
        return recurringService.upcoming(days);
    }

    @Operation(summary = "Generar los movimientos vencidos",
            description = "Crea los movimientos pendientes hasta hoy y los devuelve. Se hace solo al arrancar la aplicacion y cada noche; repetirlo no crea duplicados.")
    @PostMapping("/generate")
    public List<TransactionResponse> generateDue() {
        return recurringService.generateDue();
    }

    @Operation(summary = "Obtener un recurrente")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public RecurringTransactionResponse findById(@Parameter(description = "Id del recurrente") @PathVariable Long id) {
        return recurringService.findById(id);
    }

    @Operation(summary = "Crear un recurrente o una suscripcion",
            description = """
                    Desde su proxima fecha genera un movimiento en cada repeticion. Si `startDate` es pasada, solo fija \
                    el calendario: no se crean los movimientos anteriores a hoy.

                    Si el dia no existe en un mes (29, 30 o 31), se usa el ultimo dia de ese mes.""")
    @ApiResponse(responseCode = "201", description = "Recurrente creado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringTransactionResponse create(@Valid @RequestBody RecurringTransactionRequest request) {
        return recurringService.create(request);
    }

    @Operation(summary = "Actualizar un recurrente",
            description = "Sustituye los datos; no cambia los movimientos ya generados. Si se omiten `currency`, `subscription` o `active`, se conservan. Al reactivarlo no se generan los movimientos del tiempo en pausa.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public RecurringTransactionResponse update(@Parameter(description = "Id del recurrente") @PathVariable Long id,
                                               @Valid @RequestBody RecurringTransactionRequest request) {
        return recurringService.update(id, request);
    }

    @Operation(summary = "Eliminar un recurrente", description = "Los movimientos que ya genero se conservan.")
    @ApiResponse(responseCode = "204", description = "Recurrente eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del recurrente") @PathVariable Long id) {
        recurringService.delete(id);
    }
}
