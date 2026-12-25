package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.TransferRequest;
import com.eduoliva.portfolioapi.dto.TransferResponse;
import com.eduoliva.portfolioapi.service.TransferService;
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
@RequestMapping("/api/transfers")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_TRANSFERS)
public class TransferController {

    private final TransferService transferService;

    @Operation(summary = "Buscar traspasos", description = "Del mas reciente al mas antiguo. Sin filtros devuelve todos.")
    @GetMapping
    public List<TransferResponse> search(
            @Parameter(description = "Fecha inicial, incluida (`yyyy-MM-dd`)", example = "2026-12-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Fecha final, incluida (`yyyy-MM-dd`)", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "Id de una cuenta, sea origen o destino")
            @RequestParam(required = false) Long accountId) {
        return transferService.search(from, to, accountId);
    }

    @Operation(summary = "Obtener un traspaso")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public TransferResponse findById(@Parameter(description = "Id del traspaso") @PathVariable Long id) {
        return transferService.findById(id);
    }

    @Operation(summary = "Crear un traspaso",
            description = """
                    Mueve dinero entre dos cuentas propias. No cuenta como ingreso ni gasto y, como los movimientos, \
                    no cambia el saldo de las cuentas.

                    El dinero que va a otra persona o viene de ella se registra en Movimientos, con `paymentMethod` \
                    `BIZUM` o `TRANSFER`.""")
    @ApiResponse(responseCode = "201", description = "Traspaso creado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransferResponse create(@Valid @RequestBody TransferRequest request) {
        return transferService.create(request);
    }

    @Operation(summary = "Actualizar un traspaso", description = "Sustituye todos los datos del traspaso.")
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public TransferResponse update(@Parameter(description = "Id del traspaso") @PathVariable Long id,
                                   @Valid @RequestBody TransferRequest request) {
        return transferService.update(id, request);
    }

    @Operation(summary = "Eliminar un traspaso")
    @ApiResponse(responseCode = "204", description = "Traspaso eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del traspaso") @PathVariable Long id) {
        transferService.delete(id);
    }
}
