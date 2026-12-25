package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.CryptoTransactionRequest;
import com.eduoliva.portfolioapi.dto.CryptoTransactionResponse;
import com.eduoliva.portfolioapi.service.CryptoTransactionService;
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
@RequestMapping("/api/crypto/transactions")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_CRYPTO_TRANSACTIONS)
public class CryptoTransactionController {

    private final CryptoTransactionService transactionService;

    @Operation(summary = "Listar operaciones cripto", description = "Devuelve las operaciones de la mas reciente a la mas antigua.")
    @GetMapping
    public List<CryptoTransactionResponse> findAll(
            @Parameter(description = "Filtra por id de criptoactivo")
            @RequestParam(required = false) Long assetId) {
        return transactionService.findAll(assetId);
    }

    @Operation(summary = "Obtener una operacion cripto")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public CryptoTransactionResponse findById(@Parameter(description = "Id de la operacion") @PathVariable Long id) {
        return transactionService.findById(id);
    }

    @Operation(summary = "Registrar una operacion cripto",
            description = """
                    - `pricePerUnit` es obligatorio en compras (`BUY`) y ventas (`SELL`).
                    - Si se indica `fee`, tambien es obligatorio `feeCurrency`.
                    - Si no se indica `fiatCurrency`, se usa `EUR`.""")
    @ApiResponse(responseCode = "201", description = "Operacion registrada")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CryptoTransactionResponse create(@Valid @RequestBody CryptoTransactionRequest request) {
        return transactionService.create(request);
    }

    @Operation(summary = "Actualizar una operacion cripto",
            description = "Sustituye los datos de la operacion, con las mismas reglas que al crearla. Si se omite `fiatCurrency`, se conserva la actual.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public CryptoTransactionResponse update(@Parameter(description = "Id de la operacion") @PathVariable Long id,
                                            @Valid @RequestBody CryptoTransactionRequest request) {
        return transactionService.update(id, request);
    }

    @Operation(summary = "Eliminar una operacion cripto")
    @ApiResponse(responseCode = "204", description = "Operacion eliminada")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id de la operacion") @PathVariable Long id) {
        transactionService.delete(id);
    }
}
