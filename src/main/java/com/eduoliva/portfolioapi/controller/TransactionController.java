package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.CategoryTotalResponse;
import com.eduoliva.portfolioapi.dto.TransactionRequest;
import com.eduoliva.portfolioapi.dto.TransactionResponse;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.entity.enums.TransactionType;
import com.eduoliva.portfolioapi.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_TRANSACTIONS)
public class TransactionController {

    private final TransactionService transactionService;

    @Operation(summary = "Buscar movimientos",
            description = "Devuelve los movimientos que cumplen todos los filtros indicados, del mas reciente al mas antiguo. Sin filtros devuelve todos.")
    @GetMapping
    public List<TransactionResponse> search(
            @Parameter(description = "Fecha inicial, incluida (`yyyy-MM-dd`)", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Fecha final, incluida (`yyyy-MM-dd`)", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Tipo de movimiento")
            @RequestParam(required = false) TransactionType type,
            @Parameter(description = "Id de la categoria")
            @RequestParam(required = false) Long categoryId,
            @Parameter(description = "Id de la cuenta")
            @RequestParam(required = false) Long accountId,
            @Parameter(description = "Medio de pago")
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @Parameter(description = "Id del grupo (ej. los de un viaje)")
            @RequestParam(required = false) Long groupId) {
        return transactionService.search(from, to, type, categoryId, accountId, paymentMethod, groupId);
    }

    @Operation(summary = "Totales por categoria",
            description = "Suma de importes por categoria en un rango de fechas, en la moneda base. A los gastos se les restan sus devoluciones, que no cuentan como ingresos. Los movimientos sin categoria aparecen con `categoryId` y `categoryName` a `null`.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @GetMapping("/totals-by-category")
    public List<CategoryTotalResponse> totalsByCategory(
            @Parameter(description = "Tipo de movimiento a sumar")
            @RequestParam(defaultValue = "EXPENSE") TransactionType type,
            @Parameter(description = "Fecha inicial, incluida (`yyyy-MM-dd`)", example = "2026-11-01", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Fecha final, incluida (`yyyy-MM-dd`)", example = "2026-11-30", required = true)
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return transactionService.totalsByCategory(type, from, to);
    }

    @Operation(summary = "Obtener un movimiento")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public TransactionResponse findById(@Parameter(description = "Id del movimiento") @PathVariable Long id) {
        return transactionService.findById(id);
    }

    @Operation(summary = "Crear un movimiento",
            description = "Si se indica categoria, debe ser del mismo tipo que el movimiento (ingreso o gasto). Si no se indica moneda, se usa `EUR`. Para registrar una devolucion (p. ej. el bizum de un amigo por su parte de una cena), crea un ingreso con `reimbursedTransactionId`: reduce ese gasto en vez de contar como ingreso.")
    @ApiResponse(responseCode = "201", description = "Movimiento creado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse create(@Valid @RequestBody TransactionRequest request) {
        return transactionService.create(request);
    }

    @Operation(summary = "Actualizar un movimiento", description = "Sustituye los datos del movimiento, con las mismas reglas que al crearlo. Si se omite `currency`, se conserva la actual.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public TransactionResponse update(@Parameter(description = "Id del movimiento") @PathVariable Long id,
                                      @Valid @RequestBody TransactionRequest request) {
        return transactionService.update(id, request);
    }

    @Operation(summary = "Devoluciones de un gasto", description = "Ingresos vinculados al gasto, por fecha.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}/reimbursements")
    public List<TransactionResponse> reimbursements(@Parameter(description = "Id del gasto") @PathVariable Long id) {
        return transactionService.reimbursements(id);
    }

    @Operation(summary = "Vincular una devolucion a un gasto",
            description = "Asocia un ingreso ya registrado (p. ej. un bizum) al gasto y devuelve el gasto actualizado. Deben tener la misma moneda, y las devoluciones no pueden superar el importe del gasto.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}/reimbursements/{incomeId}")
    public TransactionResponse linkReimbursement(@Parameter(description = "Id del gasto") @PathVariable Long id,
                                                 @Parameter(description = "Id del ingreso") @PathVariable Long incomeId) {
        return transactionService.linkReimbursement(id, incomeId);
    }

    @Operation(summary = "Desvincular una devolucion", description = "El ingreso no se borra: vuelve a contar como ingreso.")
    @ApiResponse(responseCode = "204", description = "Devolucion desvinculada")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @DeleteMapping("/{id}/reimbursements/{incomeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkReimbursement(@Parameter(description = "Id del gasto") @PathVariable Long id,
                                    @Parameter(description = "Id del ingreso") @PathVariable Long incomeId) {
        transactionService.unlinkReimbursement(id, incomeId);
    }

    @Operation(summary = "Eliminar un movimiento", description = "Si es un gasto con devoluciones, estas se conservan y pasan a contar como ingresos.")
    @ApiResponse(responseCode = "204", description = "Movimiento eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del movimiento") @PathVariable Long id) {
        transactionService.delete(id);
    }
}
