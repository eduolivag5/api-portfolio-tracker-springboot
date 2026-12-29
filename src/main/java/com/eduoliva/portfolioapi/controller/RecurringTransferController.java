package com.eduoliva.portfolioapi.controller;

import com.eduoliva.portfolioapi.config.ApiErrors;
import com.eduoliva.portfolioapi.config.OpenApiConfig;
import com.eduoliva.portfolioapi.dto.RecurringTransferRequest;
import com.eduoliva.portfolioapi.dto.RecurringTransferResponse;
import com.eduoliva.portfolioapi.dto.TransferResponse;
import com.eduoliva.portfolioapi.dto.UpcomingTransferResponse;
import com.eduoliva.portfolioapi.service.RecurringTransferService;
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
@RequestMapping("/api/recurring-transfers")
@RequiredArgsConstructor
@Tag(name = OpenApiConfig.TAG_TRANSFERS)
public class RecurringTransferController {

    private final RecurringTransferService recurringService;

    @Operation(summary = "Listar traspasos fijos")
    @GetMapping
    public List<RecurringTransferResponse> findAll() {
        return recurringService.findAll();
    }

    @Operation(summary = "Proximos traspasos fijos", description = "Repeticiones previstas en los proximos dias, por fecha.")
    @ApiErrors.BadRequest
    @GetMapping("/upcoming")
    public List<UpcomingTransferResponse> upcoming(
            @Parameter(description = "Dias a partir de hoy (1-366)", example = "30")
            @RequestParam(defaultValue = "30") @Min(1) @Max(366) int days) {
        return recurringService.upcoming(days);
    }

    @Operation(summary = "Generar los traspasos vencidos",
            description = "Crea los traspasos pendientes hasta hoy. Se hace solo al arrancar y cada noche; repetirlo no crea duplicados.")
    @PostMapping("/generate")
    public List<TransferResponse> generateDue() {
        return recurringService.generateDue();
    }

    @Operation(summary = "Obtener un traspaso fijo")
    @ApiErrors.NotFound
    @GetMapping("/{id}")
    public RecurringTransferResponse findById(@Parameter(description = "Id del traspaso fijo") @PathVariable Long id) {
        return recurringService.findById(id);
    }

    @Operation(summary = "Crear un traspaso fijo",
            description = """
                    Desde su proxima fecha genera un traspaso en cada repeticion. Si `startDate` es pasada, solo fija el \
                    calendario: no se crean los traspasos anteriores a hoy. Con `fromTransferId`, ese traspaso ya \
                    apuntado cuenta como la primera repeticion.""")
    @ApiResponse(responseCode = "201", description = "Traspaso fijo creado")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringTransferResponse create(@Valid @RequestBody RecurringTransferRequest request) {
        return recurringService.create(request);
    }

    @Operation(summary = "Actualizar un traspaso fijo", description = "No cambia los traspasos ya generados.")
    @ApiErrors.BadRequest
    @ApiErrors.NotFound
    @PutMapping("/{id}")
    public RecurringTransferResponse update(@Parameter(description = "Id del traspaso fijo") @PathVariable Long id,
                                            @Valid @RequestBody RecurringTransferRequest request) {
        return recurringService.update(id, request);
    }

    @Operation(summary = "Eliminar un traspaso fijo", description = "Los traspasos que ya genero se conservan.")
    @ApiResponse(responseCode = "204", description = "Traspaso fijo eliminado")
    @ApiErrors.NotFound
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@Parameter(description = "Id del traspaso fijo") @PathVariable Long id) {
        recurringService.delete(id);
    }
}
