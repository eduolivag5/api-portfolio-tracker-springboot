package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.InvestmentTransactionRequest;
import com.eduoliva.portfolioapi.dto.InvestmentTransactionResponse;
import com.eduoliva.portfolioapi.service.InvestmentTransactionService;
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
@RequestMapping("/api/investments/transactions")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_INVESTMENT_TRANSACTIONS)
public class InvestmentTransactionController {

    private final InvestmentTransactionService transactionService;

    @Operation(summary = "Listar operaciones de inversion", description = "Devuelve las operaciones de la mas reciente a la mas antigua.")
    @GetMapping
    public List<InvestmentTransactionResponse> findAll(
            @Parameter(description = "Filtra por id de activo")
            @RequestParam(required = false) Long assetId) {
        return transactionService.findAll(assetId);
    }

    @Operation(summary = "Obtener una operacion de inversion")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public InvestmentTransactionResponse findById(@Parameter(description = "Id de la operacion") @PathVariable Long id) {
        return transactionService.findById(id);
    }

    @Operation(summary = "Registrar una operacion de inversion",
            description = """
                    - `quantity` y `pricePerUnit` son obligatorios en compras (`BUY`) y ventas (`SELL`).
                    - En un `SPLIT`, `quantity` son solo los titulos nuevos recibidos.
                    - En un `DIVIDEND` es obligatorio `grossAmount`.
                    - No se pueden vender mas titulos de los que hay en cartera en esa fecha.
                    - No crea movimientos ni cambia el saldo de la cuenta asociada.""")
    @ApiResponse(responseCode = "201", description = "Operacion registrada")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InvestmentTransactionResponse create(@Valid @RequestBody InvestmentTransactionRequest request) {
        return transactionService.create(request);
    }

    @Operation(summary = "Actualizar una operacion de inversion",
            description = "Sustituye los datos de la operacion, con las mismas reglas que al crearla.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public InvestmentTransactionResponse update(@Parameter(description = "Id de la operacion") @PathVariable Long id,
                                                @Valid @RequestBody InvestmentTransactionRequest request) {
        return transactionService.update(id, request);
    }

    @Operation(summary = "Eliminar una operacion de inversion")
    @ApiResponse(responseCode = "204", description = "Operacion eliminada")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id de la operacion") @PathVariable Long id) {
        transactionService.delete(id);
    }
}
