package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.RecurringInvestmentRequest;
import com.eduoliva.portfolioapi.dto.RecurringInvestmentResponse;
import com.eduoliva.portfolioapi.service.RecurringInvestmentService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/investments/recurring")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_INVESTMENT_TRANSACTIONS)
public class RecurringInvestmentController {

    private final RecurringInvestmentService service;

    @Operation(summary = "Compras y ventas recurrentes", description = "De cripto, acciones, ETF y fondos, por fecha de la proxima operacion.")
    @GetMapping
    public List<RecurringInvestmentResponse> findAll() {
        return service.findAll();
    }

    @Operation(summary = "Crear una compra o venta recurrente",
            description = "Si la primera fecha es hoy o ya ha pasado, se apuntan ya las operaciones que tocan (al precio de cada dia).")
    @ApiResponse(responseCode = "201", description = "Creada")
    @ApiErrors.BadRequest
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringInvestmentResponse create(@Valid @RequestBody RecurringInvestmentRequest request) {
        return service.create(request);
    }

    @Operation(summary = "Cambiar una compra o venta recurrente", description = "Con `active: false` queda en pausa.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public RecurringInvestmentResponse update(@Parameter(description = "Id") @PathVariable Long id,
                                              @Valid @RequestBody RecurringInvestmentRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Borrar una compra o venta recurrente", description = "Las operaciones ya apuntadas se quedan.")
    @ApiResponse(responseCode = "204", description = "Borrada")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id") @PathVariable Long id) {
        service.delete(id);
    }
}
